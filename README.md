# streamdiff

> One command to run the full Redis observability stack locally.

## Quickstart

```bash
git clone https://github.com/Alankrit-Singh/streamdiff
cd streamdiff
docker compose up
```

Open **http://localhost** — paste a Redis URL, hit Connect.

`docker compose up` builds images automatically the first time and skips building on subsequent runs. If you've changed code and want to force a rebuild: `docker compose up --build`.

## What starts

| Container | Role | Port |
|---|---|---|
| `frontend` | Nginx serving React app, proxies `/api` to backend | **80** ← open this |
| `backend` | Spring Boot + WebFlux API | 8090 |
| `redis` | Local Redis for testing | 6379 |

## Using your own Redis

The local Redis container is included for convenience. To connect to a real instance, just use the connection manager in the UI — paste any `redis://` or `rediss://` URL.

To remove the local Redis container entirely, edit `docker-compose.yml` and delete the `redis` service and update the backend environment:

```yaml
backend:
  environment:
    - REDIS_DEFAULT_URL=redis://:password@your-redis-host:6379
```

## Repo layout

```
streamdiff/
├── docker-compose.yml
├── backend/    Spring Boot 3 + WebFlux + Lettuce (Java 21)
└── frontend/   React 18 + Vite + Recharts (served via Nginx)
```
