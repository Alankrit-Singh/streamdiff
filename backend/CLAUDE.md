# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

**This repo is the backend only.** The React frontend lives in `../streamdiff-ui`.

## Commands

```bash
# Build (backend only)
./gradlew build

# Run locally against Redis on localhost:6379, port 8090
./run-local.sh          # run-local.sh is gitignored — contains personal Redis URLs

# Run in development
./gradlew bootRun

# Run tests
./gradlew test

# Run a single test class
./gradlew test --tests "com.streamdiff.stream.StreamExplorerSpec"
```

## Architecture

### High-level flow

```
streamdiff-ui (../streamdiff-ui, React, Vite dev server on :5173)
      │  REST /api/**                ← explore, edit, manage
      │  SSE  /api/.../health/stream ← live health push
      │  SSE  /api/.../pubsub/subscribe
      ▼
Spring WebFlux (port 8090)
      │
      ▼
ConnectionRegistry  ← ConcurrentHashMap<name, ConnectionEntry>
                       holds one StatefulRedisConnection per named connection
      │
      ├── StreamExplorer     xinfoGroups / xrange / xpending / xack
      ├── HealthSampler      Flux.interval → sampleAll → SampleBroadcaster (Sinks.Many)
      ├── CacheInspector     scan(expand) / type / ttl / get / hgetall / lrange …
      ├── PubSubMonitor      dedicated StatefulRedisPubSubConnection per subscribe call
      ├── AlertDispatcher    threshold check → WebClient POST (fire-and-forget)
      └── OtelExporter       DistributionSummary via MeterRegistry → OTLP
```

### Key design decisions

- **Raw `lettuce-core:6.3.2.RELEASE`** — not `spring-boot-starter-data-redis`. Direct access to `xinfoGroups`, `xpending`, and `StatefulRedisPubSubConnection` is required.
- **`KeyScanArgs.type("stream")`** — `StreamExplorer` and `HealthSampler` use `io.lettuce.core.KeyScanArgs` (not `ScanArgs`) to let Redis filter by type server-side. `ScanArgs` in 6.3.2 has no `.type()` method; `KeyScanArgs` (a subclass) does. This eliminates per-key `TYPE` round-trips and makes stream listing ~150ms vs ~1 min on large keyspaces.
- **`xinfoGroups(key)` returns `Flux<Object>`** (raw multi-bulk in Lettuce 6.3.x, NOT a typed model) — parsed manually via `List<Object>` alternating key-value pairs.
- **`hgetall` returns `Flux<KeyValue<K,V>>`** — collected with `.collectMap()` in `CacheInspector`.
- **`ConnectionRegistry.register()`** runs on `Schedulers.boundedElastic()` — Lettuce `connect()` / `shutdown()` are blocking.
- **`SampleBroadcaster`** holds a `Sinks.Many.multicast().onBackpressureBuffer(256)` per connection for concurrent SSE clients.
- **`HealthSampler`** uses `Flux.interval` + `onErrorContinue` so one failing stream doesn't kill the sampling loop.
- **`PubSubMonitor`** opens a *separate* `StatefulRedisPubSubConnection` per subscribe call (subscribed connections cannot issue other commands).
- **`CacheInspector.scanKeys()`** uses Reactor's `expand()` for cursor-based SCAN pagination.

### API surface

```
POST   /api/connections                             register connection (PING-validated)
GET    /api/connections                             list connections
DELETE /api/connections/{name}                      remove connection

GET    /api/connections/{name}/streams?limit=200    list stream keys (default 200, max 1000)
GET    /api/connections/{name}/streams/{s}/groups   consumer groups
GET    /api/connections/{name}/streams/{s}/messages browse messages (from/to/count params)
GET    /api/connections/{name}/streams/{s}/pending  pending summary per consumer
POST   /api/connections/{name}/streams/{s}/ack      XACK messages

GET    /api/connections/{name}/health/stream        SSE — HealthSample every 5s
GET    /api/connections/{name}/keys?pattern=*       scan keys
GET/PUT/DELETE /api/connections/{name}/keys/{key}   inspect / update / delete key

GET    /api/connections/{name}/pubsub/subscribe?channel=  SSE subscribe
GET    /api/connections/{name}/pubsub/psubscribe?pattern= SSE pattern subscribe
POST   /api/connections/{name}/pubsub/publish       publish message

POST/GET/DELETE /api/connections/{name}/alerts      configure webhook alerts
```

### Package structure

```
src/main/java/com/streamdiff/
  StreamdiffApplication.java
  config/        WebConfig, WebClientConfig, GlobalExceptionHandler
  connection/    ConnectionRegistry, ConnectionEntry (record), ConnectionController
  stream/        StreamExplorer, StreamController, GroupInfo / StreamSummary / MessageEntry …
  health/        HealthSampler, SampleBroadcaster, HealthController, HealthSample (record)
  cache/         CacheInspector, CacheController, KeyEntry / KeyValue (records)
  pubsub/        PubSubMonitor, PubSubController
  alert/         AlertDispatcher, AlertController, AlertConfig / AlertPayload (records)
  otel/          OtelExporter

src/test/groovy/com/streamdiff/
  connection/    ConnectionRegistrySpec
  stream/        StreamExplorerSpec (uses raw List<Object> mocks, not StreamGroupInfo)
  health/        HealthSamplerSpec
  alert/         AlertDispatcherSpec
```

## Stack

| Layer | Technology |
|---|---|
| Runtime | Java 21 (pinned via `gradle.properties`) |
| Framework | Spring Boot 3.3.4 + Spring WebFlux |
| Redis client | Lettuce 6.3.2.RELEASE (raw, no Spring Data Redis) |
| Frontend | [streamdiff-ui](https://github.com/mr-alankrit/streamdiff-ui) (separate repo) |
| Live updates | Server-Sent Events |
| Observability | Micrometer + OTLP registry |
| Build | Gradle 8.9 |
| Tests | Spock 2.4-groovy-4.0 on JUnit Platform |
