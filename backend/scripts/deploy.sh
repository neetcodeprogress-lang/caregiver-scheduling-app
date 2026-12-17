#!/usr/bin/env bash
# Build every image on this machine, push it to the homelab registry and restart the stack there.
# Usage: scripts/deploy.sh          (run from backend/, after `ssh-add`; PUBLIC_HOST set in .env)
#        SKIP_BUILD=1 scripts/deploy.sh   (only sync config and restart, reusing IMAGE_TAG=latest)
# Needs: Docker, ssh access to $SSH_HOST, the frontend in ../frontend (monorepo layout).
set -euo pipefail

SSH_HOST=${SSH_HOST:-homelab}
# The server's Tailscale name, e.g. myserver.my-tailnet.ts.net. Kept in .env so it isn't in the repo.
PUBLIC_HOST=${PUBLIC_HOST:-$(sed -n 's/^PUBLIC_HOST=//p' .env 2>/dev/null | tail -1)}
REGISTRY=${REGISTRY:-$PUBLIC_HOST:5443}   # Tailscale Serve -> registry on 127.0.0.1:5000
UI_DIR=${UI_DIR:-../frontend}
REMOTE_DIR=caregiver
TAG=${SKIP_BUILD:+latest}
TAG=${TAG:-$(date +%Y%m%d-%H%M%S)}

[[ -f docker-compose.homelab.yml ]] || { echo "Run from backend/" >&2; exit 1; }
[[ -n $PUBLIC_HOST ]] || { echo "Set PUBLIC_HOST in .env (the server's Tailscale name)" >&2; exit 1; }
ssh -o BatchMode=yes "$SSH_HOST" true || { echo "Cannot ssh to $SSH_HOST (did you run ssh-add?)" >&2; exit 1; }

if [[ -z ${SKIP_BUILD:-} ]]; then
  echo "==> Backend images ($REGISTRY/caregiver/*:$TAG)"
  ./mvnw -q compile jib:build -Dimage.prefix="$REGISTRY/caregiver" -Djib.to.tags="$TAG"

  echo "==> Frontend image"
  UI_IMAGE=$REGISTRY/caregiver/caregiver-ui
  docker build -q -t "$UI_IMAGE:latest" -t "$UI_IMAGE:$TAG" \
    --build-arg VITE_KEYCLOAK_URL="https://$PUBLIC_HOST:8445/" \
    --build-arg VITE_API_URL="https://$PUBLIC_HOST:8444" \
    "$UI_DIR"
  docker push -q "$UI_IMAGE:latest"
  docker push -q "$UI_IMAGE:$TAG"
fi

echo "==> Config -> $SSH_HOST:~/$REMOTE_DIR"
ssh "$SSH_HOST" "mkdir -p $REMOTE_DIR"
tar -cf - docker-compose.yml docker-compose.homelab.yml prometheus/prometheus.yml realms/ \
  | ssh "$SSH_HOST" "tar -xf - -C $REMOTE_DIR"
{ grep -v "^PUBLIC_HOST=" .env; echo; echo "PUBLIC_HOST=$PUBLIC_HOST"; echo "IMAGE_TAG=$TAG"; echo "COMPOSE_FILE=docker-compose.yml:docker-compose.homelab.yml"; } \
  | ssh "$SSH_HOST" "umask 077 && cat > $REMOTE_DIR/.env"

echo "==> Restart"
# Grafana runs as uid 472 and can't write a ./grafana dir created by Docker as root
ssh "$SSH_HOST" "cd $REMOTE_DIR && mkdir -p grafana && { [ \"\$(stat -c %u grafana)\" = 472 ] || docker run --rm --user root -v \"\$PWD/grafana:/var/lib/grafana\" --entrypoint chown grafana/grafana-oss:12.3.3 -R 472:0 /var/lib/grafana; } \
  && docker compose up -d --remove-orphans"

echo "Deployed $TAG -> https://$PUBLIC_HOST:8443"
