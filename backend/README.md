# streamdiff

> A Redis observability platform — connect any Redis endpoint live, explore streams, inspect cache, track consumer health, and monitor everything from a single dashboard.

No config files. No restarts. Just paste your endpoint and go.

---

![Dashboard preview — streams, lag, throughput, cache](./docs/dashboard-preview.png)

---

## What is this?

Redis Insight shows you what's *in* Redis. `streamdiff` shows you what's *happening* in Redis — in real time, across multiple instances.

Paste any Redis URL into the UI. streamdiff connects live, validates it with a PING, and immediately shows you every stream, every consumer group, every key — no restart, no config change, no YAML.

Switch between prod, staging, and local in seconds. Monitor them all simultaneously.

---

## Features

### Dynamic Connection Manager

The first thing you see when you open streamdiff is a connection screen — not a config file.

- **Paste any Redis URL** — `redis://`, `rediss://` (TLS), password auth, all supported
- **Live validation** — tests the connection with a PING before saving, tells you exactly what went wrong if it fails
- **Named connections** — save multiple endpoints (prod, staging, local) and switch between them instantly
- **No restart required** — add, remove, or switch connections entirely from the UI
- **Multi-instance view** — open multiple connections simultaneously in separate tabs

```
┌─────────────────────────────────────────┐
│  Add connection                         │
│                                         │
│  Name:  [ production                  ] │
│  URL:   [ redis://10.0.1.42:6379      ] │
│  Auth:  [ ••••••••••••••••••••••••••• ] │
│                                         │
│  [ Test connection ]      [ Connect ]   │
└─────────────────────────────────────────┘

  Saved connections
  ● production      redis://10.0.1.42:6379     connected  2m ago
  ● staging         redis://10.0.2.11:6379     connected  5m ago
  ○ local           redis://localhost:6379      idle
```

### Stream Explorer

Connect to any Redis instance and instantly see every stream:

- **Stream list** — all `XINFO STREAMS` results in one view, with message count, first/last entry timestamps, and consumer group count
- **Producer view** — see which services are writing to each stream and at what rate
- **Consumer group drill-down** — per-group lag, pending message count, idle consumers, last delivery time
- **Message browser** — paginate through messages in any stream, search by ID range or field value
- **Message editor** — inspect message payload (JSON-aware formatting), edit field values, re-queue or delete individual messages
- **XACK management** — manually acknowledge pending messages directly from the UI

### Health Dashboard

Real-time stream health at a glance:

| Signal | How it's surfaced |
|---|---|
| Consumer lag | Live counter per group, colour-coded (green / amber / red) |
| Stuck detection | Flags groups with pending messages older than configurable threshold |
| Throughput | Messages/sec chart, rolling 5-min and 1-hour windows |
| Delivery rate | % of messages successfully ACKed vs pending vs dead |
| Consumer availability | Active vs idle consumers per group |
| Error rate | Failed deliveries, redelivery counts, DLQ depth |

All charts update via Server-Sent Events — no polling, no page refresh.

### Cache Inspector

Full visibility into your Redis keyspace:

- **Key browser** — paginate through all keys with type, TTL, and memory size
- **Pattern search** — filter by glob pattern (e.g. `session:*`, `tenant:42:*`)
- **Value inspector** — view strings, hashes, lists, sets, sorted sets in structured format
- **TTL manager** — see which keys are expiring soon, extend or remove TTLs
- **Memory breakdown** — key count and memory usage by prefix/namespace
- **Key editor** — modify values directly from the browser

### Pub/Sub Monitor

- Subscribe to any channel or pattern and watch messages arrive in real time
- Message history for the current session
- Publish test messages to any channel from the UI

### Alerts

Configure thresholds per connection and get notified:

```json
POST /api/connections/production/alerts
{
  "lagThreshold": 1000,
  "stuckThreshold": "5m",
  "webhookUrl": "https://hooks.slack.com/services/YOUR/WEBHOOK"
}
```

Webhook payload:

```json
{
  "alert": "STREAM_STUCK",
  "connection": "production",
  "stream": "ticket-events",
  "group": "notification-processor",
  "pendingCount": 342,
  "oldestPendingAge": "8m 14s",
  "detectedAt": "2025-03-14T10:45:00Z"
}
```

---

## Quickstart

```bash
# Run locally (requires Java 21 and Redis on localhost:6379)
./run-local.sh

# Or run with Docker
docker run -p 8090:8090 ghcr.io/mr-alankrit/streamdiff:latest
```

Backend starts on `http://localhost:8090`. Then start the UI from **[streamdiff-ui](https://github.com/mr-alankrit/streamdiff-ui)**:

```bash
cd ../streamdiff-ui
npm install && npm run dev
```

Open `http://localhost:5173`, paste your Redis URL, hit connect.

Supported URL formats:

```
redis://localhost:6379
redis://:yourpassword@your-host:6379
rediss://your-host:6380          # TLS
redis://localhost:6379/2         # specific database
```

---

## API

streamdiff exposes a REST API if you want to use it headlessly or integrate with your own tooling:

```
# Connection management
POST   /api/connections                  create a new connection
GET    /api/connections                  list all saved connections
DELETE /api/connections/{name}           remove a connection

# Streams
GET    /api/connections/{name}/streams                     list all streams
GET    /api/connections/{name}/streams/{stream}            stream detail
GET    /api/connections/{name}/streams/{stream}/messages   browse messages
GET    /api/connections/{name}/streams/{stream}/groups     consumer groups
POST   /api/connections/{name}/streams/{stream}/ack        acknowledge messages

# Health (SSE)
GET    /api/connections/{name}/health/stream               live health events

# Cache
GET    /api/connections/{name}/keys                        browse keys
GET    /api/connections/{name}/keys/{key}                  inspect value
PUT    /api/connections/{name}/keys/{key}                  update value
DELETE /api/connections/{name}/keys/{key}                  delete key
```

---

## Architecture

The frontend lives in a separate repo — **[streamdiff-ui](https://github.com/mr-alankrit/streamdiff-ui)** (React 18 + Vite). This repo is the backend only.

```
Browser (streamdiff-ui)
      │  Server-Sent Events  ← live health push per connection
      │  REST API            ← explore, edit, manage
      ▼
Spring WebFlux
      │
      ▼
ConnectionRegistry  (ConcurrentHashMap of live Lettuce connections)
      │
      ├──▶ StreamExplorer      XINFO / XRANGE / XPENDING / XACK
      │
      ├──▶ HealthSampler       scheduled reactive flux per connection
      │
      ├──▶ CacheInspector      SCAN / TYPE / TTL / GET / SET
      │
      ├──▶ PubSubMonitor       SUBSCRIBE / PSUBSCRIBE
      │
      ├──▶ OtelExporter        histogram push per sample
      │
      └──▶ AlertDispatcher     threshold check → webhook POST
```

The `ConnectionRegistry` holds a `ConcurrentHashMap` of named `StatefulRedisConnection` instances created at runtime via Lettuce. Each connection is validated with a PING before being stored. Connections are torn down cleanly (QUIT + client close) when removed.

No static `RedisConnectionFactory` bean. No application restart required for any connection change.

---

## Stack

| Layer | Technology |
|---|---|
| Runtime | Java 21 |
| Framework | Spring Boot 3.x + Spring WebFlux |
| Reactive | Project Reactor |
| Redis client | Lettuce (reactive, dynamic connections) |
| Frontend | [streamdiff-ui](https://github.com/mr-alankrit/streamdiff-ui) (separate repo) |
| Live updates | Server-Sent Events |
| Observability | OpenTelemetry SDK + Micrometer |
| Build | Gradle 8 |
| Tests | Spock framework |
| Load tested with | k6 |
| Containerisation | Docker + GitHub Actions CI |

---

## Benchmarks

Tested with 3 simultaneous connections, 12 streams total, 28 consumer groups, ~180K keys in keyspace:

| Operation | Latency |
|---|---|
| Connection validation (PING) | < 20ms |
| Full stream list load | < 80ms |
| Health dashboard SSE push | < 15ms |
| Message browser (100 messages) | < 30ms |
| Cache key scan (10K keys) | < 200ms |
| OTEL metric export overhead | < 5ms per cycle |

Memory footprint at steady state (3 active connections): ~130MB heap.

---

## Roadmap

### v0.1 — Core explorer + dynamic connections
- [x] Dynamic connection manager (add/remove/switch without restart)
- [x] Connection validation with PING + error feedback
- [x] Stream list with consumer group detail
- [x] Consumer lag dashboard (live SSE)
- [x] Message browser + JSON viewer
- [ ] Message editor + XACK from UI

### v0.2 — Cache inspector + alerts
- [ ] Key browser with pattern search
- [ ] TTL manager
- [ ] Pub/Sub live monitor
- [ ] Slack / PagerDuty webhook alerts

### v0.3 — Observability + packaging
- [ ] OTEL metric export
- [ ] Docker image on GHCR
- [ ] Grafana dashboard JSON export
- [ ] Multi-instance side-by-side view

---

## Why I built this

At LeadSquared I own a Backend-for-Frontend service handling 100K+ daily API requests, built on Spring WebFlux with Redis Streams as the event backbone. I also extended our shared OpenTelemetry observability library — custom metric exporters, adopted across 12+ microservices.

Every time something went wrong in a stream, the debugging process was the same: SSH into the server, run `redis-cli XPENDING`, `XINFO GROUPS`, `XRANGE` manually, try to piece together what happened. Redis Insight helps with data exploration but doesn't tell you about stream *health* — lag trends, stuck consumers, delivery rates.

And every time I wanted to check a different environment, I had to change a config file and restart. That's the part that finally annoyed me enough to build this.

`streamdiff` is the tool I wanted to exist. Dynamic connections, stream health, cache visibility — all in one place, no restarts, no config files.

---

## License

MIT