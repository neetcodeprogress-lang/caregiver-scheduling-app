# Caregiver Scheduling App

A shared log and scheduling tool for families who split caregiving between several part-time caregivers. Caregivers record what happened during their time (meals, water, sleep, restroom, medication, anything else) and set when they're available. A manager schedules shifts inside that availability.

## Demo

https://github.com/user-attachments/assets/26614086-a696-4823-93e9-b310c9d1ce73

86 seconds, no sound. What happens in it:

1. **A manager asks Claude to plan next week.** Claude suggests shifts from caregivers' availability. The app then checks every shift against the scheduling rules and works out which hours would still be uncovered: the yellow "Still not covered" line comes from the code, not from Claude.
2. **Each caregiver gets an email for every new shift.** Locally the emails go to Mailpit, a test inbox. Sending real email only needs SMTP settings in `.env`.
3. **Managers can read every care log but can't write them**, so there's no "Create new log" button for them.
4. **Logged in as a caregiver:** their own schedule and availability, then a question to Claude about the care logs. Claude answers only from what the logs say, with dates.
5. **Suggestions:** Claude reads everyone's care logs from the last 30 days and suggests meals, habits and routines to try.

The care logs are made-up demo data about one fictional person (`backend/scripts/demo-data.sh`).

## How it works

```mermaid
flowchart LR
    UI[React frontend<br/>Vite] -->|Bearer token| GW[API Gateway<br/>Spring Cloud Gateway]
    UI -->|login| KC[Keycloak]
    GW -->|validates JWT| KC
    GW --> US[user-service<br/>MySQL]
    GW --> SS[schedule-service<br/>MySQL]
    GW --> CS[carelog-service<br/>MongoDB]
    GW --> AI[ai-service]
    AI -->|last 30 days of logs| CS
    AI -->|availability, shifts| SS
    AI -->|caregivers| US
    AI -->|suggestions, questions, schedules| CL[Claude API]
    SS -->|checks user exists| US
    SS -->|shift events| K[(Kafka)]
    CS -->|carelog events| K
    K --> NS[notification-service<br/>email]
    EU[Eureka<br/>discovery-server] -.-> GW
```

- **Frontend:** React (Vite). Logs in through Keycloak and calls everything through the gateway.
- **API gateway:** the single entry point. It validates Keycloak tokens, handles CORS and routes `/api/**` to the services it finds through Eureka.
- **user-service:** user profiles, created on first login from the Keycloak token.
- **schedule-service:** caregiver availability and shifts. A shift has to fall inside the caregiver's availability and can't overlap another shift. Creating one publishes a Kafka event.
- **carelog-service:** care log entries (category + description), newest first.
- **ai-service:** asks Claude (Anthropic's API) about the care logs. It reads everyone's care logs from the last 30 days from carelog-service, then either returns 3 to 5 ideas to try (meals, habits, routines) as structured JSON the page shows as cards, or answers a question someone typed, using only what the logs say. For managers it also plans a week of shifts from everyone's availability (schedule-service) and the shifts already scheduled. It checks every shift Claude proposes against the scheduling rules and works out which hours would still be uncovered.
- **notification-service:** consumes Kafka events and emails the caregiver the date and time when they're scheduled. Locally the emails go to Mailpit, a fake mail server with a web inbox.
- **Observability:** Zipkin for distributed tracing, Prometheus + Grafana for metrics.

There are two roles. **Managers** see every caregiver's availability and create shifts. **Caregivers** set their availability, see their own shifts and write care logs. Anyone logged in can ask Claude a question about the care logs, or for suggestions, on the care log page. On the shifts page, managers can have Claude suggest a week's schedule and create the shifts they like with one click.

## Running it locally

You need Docker (with compose), Java 21 and Node.js.

```bash
cd backend
cp .env.example .env              # fill in KEYCLOAK_SECRET (openssl rand -hex 32)
./mvnw compile jib:dockerBuild    # build the service images
docker compose up -d              # start everything (Keycloak takes 1-2 minutes)

cd ../frontend
cp .env.example .env
npm install
npm run dev                       # http://localhost:3001
```

Shift emails show up in Mailpit at http://localhost:8025. To send real email, put your provider's SMTP settings in `backend/.env` (see `backend/.env.example`). For the AI features, put an Anthropic API key in `backend/.env` as `ANTHROPIC_API_KEY`; without it the rest of the app works and the AI parts say they aren't set up.

Test logins: `manager1`, `caregiver1`, `caregiver2` and `caregiver3`, all with password `password`. For demo data (three weeks of care logs and everyone's availability), run `scripts/demo-data.sh` in `backend/`. The passwords in the compose files and the realm are local dev defaults only. Real keys go in `.env`, which is git-ignored.

More detail: [backend/README.md](backend/README.md) and [frontend/README.md](frontend/README.md).

## Project history

- **Feb & Mar 2026: V1.** I built it by hand as two repos, `caregiver-parent` (backend) and `caregiver-ui` (frontend), both now archived.
- **Oct 2026:** I got V1 running again and upgraded it with AI help (Claude): Spring Boot 4 / Java 21, newer databases, Kafka without Zookeeper, Create React App → Vite, and a homelab deployment.
- **Nov 2026:** I merged both repos into this one, keeping their full history under `backend/` and `frontend/`. The tag [`v1`](../../tree/v1) marks that point. Older merge messages mention PR numbers like `#11`; those refer to PRs in the archived repos, not this one.
- **Nov & Dec 2026: V2**, on top of `v1`, built with Claude Code (Anthropic's coding agent). I decided what to build and in what order (the bugs and security holes first, then email, then the Claude features), tried the features in the running app, and merged every change through a PR with CI. Claude wrote nearly all of the code; the commits since `v1` carry a `Co-Authored-By: Claude` line.

