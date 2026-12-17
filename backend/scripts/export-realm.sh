#!/usr/bin/env bash
# Export the caregiver-parent realm from the running Keycloak container into realms/,
# stripping the realm's signing keys and replacing the gateway client secret with a
# ${KEYCLOAK_SECRET} placeholder so the file is safe to commit. The frontend client's deployed
# address goes back to the ${UI_ORIGIN} placeholder (filled in from compose on import).
# Usage: scripts/export-realm.sh   (run from backend/, with the stack up)
set -euo pipefail

REALM=caregiver-parent
OUT=realms/$REALM-realm.json
TMP=$(mktemp)
trap 'rm -f "$TMP"' EXIT

# kc.sh export starts a second Keycloak inside the container; its "Address already in use"
# error for the management port is harmless as long as the file gets written.
docker exec keycloak rm -rf /tmp/kc-export
docker exec keycloak /opt/keycloak/bin/kc.sh export --dir /tmp/kc-export --realm "$REALM" --users realm_file >/dev/null 2>&1 || true
docker cp "keycloak:/tmp/kc-export/$REALM-realm.json" "$TMP" >/dev/null

python3 - "$TMP" "$OUT" <<'EOF'
import json, sys
src, out = sys.argv[1], sys.argv[2]
r = json.load(open(src))
keys = r["components"].pop("org.keycloak.keys.KeyProvider", [])
for c in r["clients"]:
    if c["clientId"] == "spring-cloud-client":
        c["secret"] = "${KEYCLOAK_SECRET}"
    if c["clientId"] == "caregiver-ui-client":
        c["redirectUris"] = ["http://localhost:3001/*", "${UI_ORIGIN}/*"]
        c["webOrigins"] = ["http://localhost:3001", "${UI_ORIGIN}"]
        c["attributes"]["post.logout.redirect.uris"] = "http://localhost:3001/*##${UI_ORIGIN}/*"
json.dump(r, open(out, "w"), indent=2)
print(f"Wrote {out} (removed {len(keys)} key providers, secret replaced with placeholder)")
EOF

SECRET=$(grep '^KEYCLOAK_SECRET=' .env | cut -d= -f2- || true)
if [[ -n $SECRET ]] && grep -qF -- "$SECRET" "$OUT"; then
  echo "ERROR: real KEYCLOAK_SECRET found in $OUT, do not commit it" >&2; exit 1
fi
