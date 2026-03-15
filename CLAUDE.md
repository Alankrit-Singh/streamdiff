# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

`streamdiff` is the self-contained monorepo. Everything needed to run the full stack lives here:

```
streamdiff/
├── docker-compose.yml
├── backend/    ← Spring Boot + WebFlux (Java 21, Lettuce, Gradle)
└── frontend/   ← React 18 + Vite (served by Nginx in Docker)
```

## Commands

```bash
docker compose up               # start (builds images automatically on first run)
docker compose up --build       # force rebuild after code changes
docker compose up -d            # start in background
docker compose down             # stop and remove containers
docker compose logs -f          # tail all logs
docker compose up -d --no-deps --build backend   # rebuild + restart one service
```

Open **http://localhost** — Nginx serves the React app and proxies `/api` to the backend.

## Architecture

```
Browser → :80 (Nginx in frontend container)
              ├── /           → serves React SPA from dist/
              └── /api/*      → proxy_pass → backend:8090 (Spring Boot)
                                              └── redis:6379
```

- **frontend** — Nginx container, built from `../streamdiff-ui`. Handles SPA routing and SSE proxying (buffering disabled, `proxy_read_timeout 3600s`).
- **backend** — Spring Boot container, built from `../streamdiff-backend`. Waits for Redis healthcheck before starting.
- **redis** — `redis:7-alpine`. Exposed on `localhost:6379` for local tooling access.

## Service startup order

`redis` (healthy) → `backend` (healthy, ~30s) → `frontend`

The backend `start_period: 30s` accounts for Gradle having pre-built the JAR in the image — Spring Boot itself starts in ~2s, but the healthcheck gives it room.

## Using an external Redis

To point at a real Redis instead of the local container, remove the `redis` service and set the backend environment:

```yaml
backend:
  environment:
    - REDIS_DEFAULT_URL=redis://:password@your-redis-host:6379
```

## Ports

| Port | Service |
|---|---|
| 80 | Frontend (Nginx) — main entry point |
| 8090 | Backend (direct access, optional) |
| 6379 | Redis (direct access, optional) |
