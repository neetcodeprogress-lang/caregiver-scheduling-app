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
| `notification-service` | Consumes Kafka events and sends SMS via Twilio (to be replaced by email) | — |

Supporting containers: Keycloak (+ its own MySQL), Kafka + Zookeeper, Zipkin, Prometheus, Grafana.

## Prerequisites

- Docker with the compose plugin (your user in the `docker` group, or use `sudo`)
- Java 17+ (Maven is **not** needed; use the included `./mvnw`)
- Node.js + npm for the frontend
- ~10 GB free where Docker stores images. Check with `docker info --format '{{.DockerRootDir}}'`
  (see [Troubleshooting](#troubleshooting) if your root partition is small)

## Setup

### 1. Create `.env`

In `caregiver-parent/`, create a `.env` file (it is git-ignored):

```
KEYCLOAK_SECRET=<any long random string>
TWILIO_ACCOUNT_SID=dummy
TWILIO_AUTH_TOKEN=dummy
TWILIO_PHONE_NUMBER=
```

`KEYCLOAK_SECRET` becomes the gateway client's secret when Keycloak imports the realm, and the
gateway uses the same value. Generate one with `openssl rand -hex 32`.
The Twilio values can stay dummy; SMS sending just fails in the notification-service log.

### 2. Build the service images

```
./mvnw compile jib:dockerBuild
```

Jib builds all six services straight into your local Docker as `neetcodeprogress/<service>:latest`.
No Dockerfiles or registry needed. Re-run this after changing backend code.

### 3. Start the stack

```
docker compose up -d
```

The first start pulls ~3 GB of images. Keycloak takes 1-2 minutes to become healthy and the gateway
waits for it. Check that the four business services registered with Eureka:

```
curl -s -H 'Accept: application/json' http://localhost:8761/eureka/apps | grep -o '"app":"[A-Z-]*"' | sort -u
```

You should see `CARELOG-SERVICE`, `NOTIFICATION-SERVICE`, `SCHEDULE-SERVICE` and `USER-SERVICE`.

### 4. Start the frontend

In the `caregiver-ui` repo:

```
npm install
npm start
```

Open http://localhost:3001 and log in with a test user.

### 5. Run the smoke test

```
scripts/smoke-test.sh
```

It logs in as both test users and exercises every route through the gateway: users, availability,
shift rules (outside availability → 400, overlap → 409) and care logs. All checks should pass.
To test another host: `GATEWAY=http://host:8181 KEYCLOAK=http://host:8080 scripts/smoke-test.sh`.

## Test users

The realm import creates two users (dev only; never expose these to the internet):

| Username | Password | Role (`user-type`) |
|---|---|---|
| `manager1` | `password` | `MANAGER`: creates shifts, sees everyone's availability |
| `caregiver1` | `password` | `CAREGIVER`: sets availability, sees own shifts, writes care logs |

## URLs

| What | URL | Login |
|---|---|---|
| Frontend | http://localhost:3001 | test users above |
| API gateway | http://localhost:8181 | Bearer token |
| Keycloak admin | http://localhost:8080 | `admin` / `admin` |
| Eureka | http://localhost:8761 | — |
| Grafana | http://localhost:3000 | `admin` / `password` |
| Prometheus | http://localhost:9090 | — |
| Zipkin | http://localhost:9411 | — |

## Keycloak realm

`realms/caregiver-parent-realm.json` is imported automatically **only when the realm doesn't exist yet**
(first start, or after deleting it). It defines:

- `caregiver-ui-client`: public client for the frontend (PKCE), allowed from `http://localhost:3001`
- `spring-cloud-client`: confidential client for the gateway; secret comes from `KEYCLOAK_SECRET`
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
- Notification SMS fails until Twilio is replaced with email.
