# caregiver-ui

React frontend for the caregiver app, built with [Vite](https://vite.dev). The backend lives in the
[`caregiver-parent`](https://github.com/neetcodeprogress-lang/caregiver-parent) repo; start it first
(see its README).

## Setup

```
cp .env.example .env
npm install
npm run dev
```

Open http://localhost:3001 and log in with a test user (`manager1` / `password` or
`caregiver1` / `password`). The port is fixed because Keycloak's `caregiver-ui-client` only allows
redirects to `localhost:3001`.

## Scripts

| Command | What it does |
|---|---|
| `npm run dev` (or `npm start`) | Dev server on :3001 with hot reload |
| `npm run build` | Production build into `dist/` |
| `npm run preview` | Serves `dist/` on :3001 |
| `npm test` | Vitest in watch mode (`npm test -- --run` for a single run) |

## Configuration

Set in `.env` for development, or as Docker build args for the production image. Vite bakes them into
the bundle at build time, so changing them needs a rebuild.

| Variable | Default |
|---|---|
| `VITE_KEYCLOAK_URL` | `http://localhost:8080/` |
| `VITE_KEYCLOAK_REALM` | `caregiver-parent` |
| `VITE_KEYCLOAK_CLIENT_ID` | `caregiver-ui-client` |
| `VITE_API_URL` | `http://localhost:8181` (gateway) |

## Production image

```
docker build --build-arg VITE_KEYCLOAK_URL=https://... --build-arg VITE_API_URL=https://... -t caregiver-ui .
```

nginx serves `dist/` on port 80. `caregiver-parent/scripts/deploy.sh` builds and ships it to the homelab.
