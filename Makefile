.PHONY: up down restart rebuild logs ps

## Start everything (builds images automatically on first run)
up:
	docker compose up

## Start in background
up-d:
	docker compose up -d

## Force rebuild all images then start
rebuild:
	docker compose up --build

## Stop and remove containers
down:
	docker compose down

## Restart all services
restart:
	docker compose restart

## Tail logs
logs:
	docker compose logs -f

## Show running containers
ps:
	docker compose ps
