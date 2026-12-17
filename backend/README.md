# caregiver-parent

Backend for the Caregiver app: Spring Boot microservices behind a Spring Cloud Gateway, with
Keycloak for login, Kafka for events, and Prometheus/Grafana/Zipkin for observability.
Managers schedule shifts inside caregivers' availability; caregivers see their shifts and write care logs.

The React frontend lives in the separate [`caregiver-ui`](https://github.com/neetcodeprogress-lang/caregiver-ui) repo.

## Services

| Service | What it does | Storage |
|---|---|---|
| `api-gateway` | Single entry point on **:8181**; validates Keycloak tokens, routes `/api/**` | — |
| `discovery-server` | Eureka service registry | — |
| `user-service` | User profiles, synced from Keycloak on first login (`/api/user`) | MySQL `mysql-user` |
| `schedule-service` | Availability and shifts (`/api/schedule/availability`, `/api/schedule/shift`) | MySQL `mysql-schedule` |
| `carelog-service` | Care logs (`/api/carelog`) | MongoDB `mongo-carelog` |
| `notification-service` | Consumes Kafka events and emails caregivers about new shifts (SMTP) | — |
| `ai-service` | Claude suggestions and answers to questions from the last 30 days of care logs (`POST /api/ai/carelog-suggestions`, `POST /api/ai/carelog-question`), and a week's schedule for managers (`POST /api/ai/shift-suggestions`) | — (reads carelog-, schedule- and user-service) |

Supporting containers: Keycloak (+ its own MySQL), Kafka (KRaft), Mailpit, Zipkin, Prometheus, Grafana.

## Prerequisites

- Docker with the compose plugin (your user in the `docker` group, or use `sudo`)
- Java 21+ (Maven is **not** needed; use the included `./mvnw`)
- Node.js + npm for the frontend
- ~10 GB free where Docker stores images. Check with `docker info --format '{{.DockerRootDir}}'`
  (see [Troubleshooting](#troubleshooting) if your root partition is small)

## Setup

### 1. Create `.env`

In `caregiver-parent/`, create a `.env` file (it is git-ignored):

```
KEYCLOAK_SECRET=<any long random string>
```

`KEYCLOAK_SECRET` becomes the `spring-cloud-client` secret when Keycloak imports the realm. Generate one with `openssl rand -hex 32`.
Without any `MAIL_*` values, shift emails go to Mailpit (http://localhost:8025). For real email, add your
provider's SMTP settings (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH=true`,
`MAIL_STARTTLS=true`, `MAIL_FROM`); see `.env.example`. For the AI features, add `ANTHROPIC_API_KEY` (from the
Claude Console); only the `ai-service` container gets it. `scripts/deploy.sh` copies `.env` to the homelab too.

### 2. Build the service images

```
./mvnw compile jib:dockerBuild
```

Jib builds all seven services straight into your local Docker as `neetcodeprogress/<service>:latest`.
No Dockerfiles or registry needed. Re-run this after changing backend code.

### 3. Start the stack

```
docker compose up -d
```

The first start pulls ~3 GB of images. Keycloak takes 1-2 minutes to become healthy and the gateway
waits for it. Check that the five business services registered with Eureka:

```
curl -s -H 'Accept: application/json' http://localhost:8761/eureka/apps | grep -o '"app":"[A-Z-]*"' | sort -u
```

You should see `AI-SERVICE`, `CARELOG-SERVICE`, `NOTIFICATION-SERVICE`, `SCHEDULE-SERVICE` and `USER-SERVICE`.

### 4. Start the frontend

In the `caregiver-ui` repo:

```
npm install
cp .env.example .env
npm run dev
```

Open http://localhost:3001 and log in with a test user.

### 5. Run the smoke test

```
scripts/smoke-test.sh
```

It logs in as `manager1` and `caregiver1` and exercises every route through the gateway: users, availability,
shift rules (outside availability → 400, overlap → 409) and care logs. All checks should pass. Locally it
deletes the care log it created at the end.
To test another host: `GATEWAY=http://host:8181 KEYCLOAK=http://host:8080 scripts/smoke-test.sh`.
It only checks that the AI routes work; `AI=1 scripts/smoke-test.sh` also asks Claude for suggestions,
an answer to a question and a week's schedule (real API calls that cost a few cents together, and need `ANTHROPIC_API_KEY` in `.env`).

## Demo data

```
scripts/demo-data.sh
```

Creates `caregiver2` and `caregiver3` in Keycloak if they're missing, gives the three caregivers a weekly
availability, and **replaces all care logs** with three weeks of sample logs about one person (dated relative
to today, in Central time, so re-run it right before a demo). Run it on the machine running the stack.

## Test users

The realm import creates these users (dev only; never expose these to the internet). On a Keycloak that
was set up before `caregiver2`/`caregiver3` were added, `scripts/demo-data.sh` creates them.

| Username | Password | Role (`user-type`) |
|---|---|---|
| `manager1` | `password` | `MANAGER`: creates shifts, sees everyone's availability |
| `caregiver1` | `password` | `CAREGIVER`: sets availability, sees own shifts, writes care logs |
| `caregiver2` | `password` | `CAREGIVER` |
| `caregiver3` | `password` | `CAREGIVER` |

## URLs

| What | URL | Login |
|---|---|---|
| Frontend | http://localhost:3001 | test users above |
| API gateway | http://localhost:8181 | Bearer token |
| Keycloak admin | http://localhost:8080 | `admin` / `admin` |
| Eureka | http://localhost:8761 | — |
| Grafana | http://localhost:3000 | `admin` / `password` |
| Prometheus | http://localhost:9090 | — |
| Mailpit (caught emails) | http://localhost:8025 | — |
| Zipkin | http://localhost:9411 | — |

## Keycloak realm

`realms/caregiver-parent-realm.json` is imported automatically **only when the realm doesn't exist yet**
(first start, or after deleting it). It defines:

- `caregiver-ui-client`: public client for the frontend (PKCE), allowed from `http://localhost:3001`
  and the homelab origin `https://homelab.oarfish-universe.ts.net:8443`
- `spring-cloud-client`: confidential client (currently unused; the gateway only validates tokens);
  secret comes from `KEYCLOAK_SECRET`
- `user-type` (`MANAGER`/`CAREGIVER`) and `phone-number` user attributes, added to tokens by the
  `caregiver-claims` client scope. The gateway turns them into `X-User-*` headers.

The file deliberately contains **no signing keys** (Keycloak generates them on import) and only a
`${KEYCLOAK_SECRET}` placeholder for the client secret.

**Changing the realm:** edit it in the admin UI, then run:

```
scripts/export-realm.sh
```

This writes the export back to `realms/`, strips the keys and replaces the secret with the placeholder.
Don't export by hand with `kc.sh export`; the raw export contains private keys.

## Day-to-day

```
docker compose down                      # stop everything (data is kept)
docker compose up -d                     # start again
./mvnw compile jib:dockerBuild && docker compose up -d   # rebuild after code changes
docker logs -f <service>                 # follow one service's logs
```

Data lives in git-ignored folders next to the compose file: `mysql-*`, `mongo-data`,
`keycloak_mysql_data`, `grafana`. Delete them for a clean slate.

## Homelab deployment

The code stays on the dev machine; the homelab server (`ssh homelab`) only runs images. Everything is
reachable from the tailnet only, over HTTPS via Tailscale Serve:

| What | URL | Server port |
|---|---|---|
| Frontend | https://homelab.oarfish-universe.ts.net:8443 | 127.0.0.1:3001 (nginx) |
| API gateway | https://homelab.oarfish-universe.ts.net:8444 | 127.0.0.1:8181 |
| Keycloak | https://homelab.oarfish-universe.ts.net:8445 | 127.0.0.1:8080 |
| Image registry | https://homelab.oarfish-universe.ts.net:5443 | 127.0.0.1:5000 |

All other ports (databases, Kafka, Grafana, Eureka, ...) are bound to `127.0.0.1` on the server; reach
them with an SSH tunnel, e.g. `ssh -L 3000:localhost:3000 homelab` for Grafana.

**Deploy** (from `caregiver-parent/`, with `caregiver-ui` checked out next to it):

```
ssh-add                 # once per login session
scripts/deploy.sh
```

It builds the six service images with Jib and the frontend image (`caregiver-ui/Dockerfile`), pushes
them to the registry tagged `latest` and a timestamp, copies the compose files, `prometheus/`,
`realms/` and `.env` to `~/caregiver` on the server, and runs `docker compose up -d` there with
`docker-compose.homelab.yml` on top. The server's `.env` pins `IMAGE_TAG` to that timestamp; to roll
back, edit it there and re-run `docker compose up -d` (the server `.env` also sets `COMPOSE_FILE`, so
plain `docker compose` commands there use both files). Turning it on/off: see `../HOMELAB.md`.
`SKIP_BUILD=1 scripts/deploy.sh` only syncs config and restarts.

**Verify:**

```
GATEWAY=https://homelab.oarfish-universe.ts.net:8444 KEYCLOAK=https://homelab.oarfish-universe.ts.net:8445 scripts/smoke-test.sh
```

**One-time server setup** (already done):

```
docker run -d --name registry --restart=always -p 127.0.0.1:5000:5000 -v <volume>:/var/lib/registry registry:2
tailscale serve --bg --https=5443 http://127.0.0.1:5000
tailscale serve --bg --https=8443 http://127.0.0.1:3001
tailscale serve --bg --https=8444 http://127.0.0.1:8181
tailscale serve --bg --https=8445 http://127.0.0.1:8080
```

Keycloak's public URL is set with `KC_HOSTNAME` in `docker-compose.homelab.yml` (the gateway still
fetches keys from `http://keycloak:8080`). The frontend's Keycloak and API URLs are baked in at image
build time (`VITE_*` build args in `deploy.sh`).

## Troubleshooting

**`no space left on device` while pulling.** Docker stores images under `/var/lib` by default.
If `/` is a small partition, move Docker and containerd storage to a bigger disk:

```
sudo systemctl stop docker.socket docker containerd
sudo mkdir -p /etc/docker /etc/containerd /home/docker-data
echo '{ "data-root": "/home/docker-data/docker" }' | sudo tee /etc/docker/daemon.json
printf 'version = 3\nroot = "/home/docker-data/containerd"\n' | sudo tee /etc/containerd/config.toml
sudo systemctl start containerd docker
```

The containerd file is needed because recent Docker versions store images through containerd.

**`api-gateway` exits right after starting, with `Realm does not exist`.** The realm wasn't imported.
Check that `realms/caregiver-parent-realm.json` exists, then `docker compose restart keycloak`, wait
until it's healthy, and `docker compose start api-gateway`.

**Grafana keeps restarting with `GF_PATHS_DATA='/var/lib/grafana' is not writable`.** Docker created
`./grafana` as root, but Grafana runs as user 472. Fix it once:

```
docker run --rm --user root -v "$PWD/grafana:/var/lib/grafana" --entrypoint chown grafana/grafana-oss:12.3.3 -R 472:0 /var/lib/grafana
docker compose restart grafana
```

**`permission denied` on `/var/run/docker.sock`.** Add yourself to the `docker` group
(`sudo usermod -aG docker $USER`), then log out and back in.

## Known issues

Tracked in the project TODO. The main ones:

- Forbidden actions return **422** instead of 403 (`UserForbiddenException` mapping).
- Schedule routes trust `X-User-*` headers sent by the browser; only the user route gets them from the token.
