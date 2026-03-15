package com.streamdiff.cache;

import com.streamdiff.connection.ConnectionRegistry;
import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class CacheInspector {

    private final ConnectionRegistry registry;
    private final int pageSize;

    public CacheInspector(ConnectionRegistry registry,
                          @Value("${streamdiff.scan.page-size:200}") int pageSize) {
        this.registry = registry;
        this.pageSize = pageSize;
    }

    /**
     * Scans keys matching the pattern using Reactor expand() for cursor pagination.
     * Returns a continuous Flux — callers take() the page size they need.
     */
    public Flux<KeyEntry> scanKeys(String connectionName, String pattern) {
        RedisReactiveCommands<String, String> rx = registry.reactive(connectionName);
        String glob = (pattern == null || pattern.isBlank()) ? "*" : pattern;
        ScanArgs args = ScanArgs.Builder.matches(glob).limit(pageSize);

        return rx.scan(args)
                .expand(cursor -> cursor.isFinished()
                        ? Mono.empty()
                        : rx.scan(cursor, args))
                .flatMapIterable(KeyScanCursor::getKeys)
                .flatMap(key -> enrichKey(rx, key))
                .filter(entry -> !"stream".equals(entry.type()));
    }

    /** Returns the key's type, TTL, and typed value. */
    public Mono<KeyValue> getKey(String connectionName, String key) {
        RedisReactiveCommands<String, String> rx = registry.reactive(connectionName);
        return rx.type(key)
                .flatMap(type -> rx.ttl(key)
                        .flatMap(ttl -> fetchValue(rx, key, type)
                                .map(value -> new KeyValue(key, type, value, ttl))));
    }

    /** Updates a string key's value and optionally its TTL. */
    public Mono<Void> setKey(String connectionName, String key, KeyUpdateRequest req) {
        RedisReactiveCommands<String, String> rx = registry.reactive(connectionName);
        Mono<String> set = rx.set(key, req.value());
        if (req.ttl() != null && req.ttl() > 0) {
            return set.then(rx.expire(key, req.ttl())).then();
        }
        return set.then();
    }

    /** Deletes a key. Returns number of deleted keys (0 or 1). */
    public Mono<Long> deleteKey(String connectionName, String key) {
        return registry.reactive(connectionName).del(key);
    }

    // ── Private helpers ──────────────────────────────────────────────────

    private Mono<KeyEntry> enrichKey(RedisReactiveCommands<String, String> rx, String key) {
        return Mono.zip(
                rx.type(key).defaultIfEmpty("none"),
                rx.ttl(key).defaultIfEmpty(-1L),
                rx.memoryUsage(key).defaultIfEmpty(0L)
        ).map(t -> new KeyEntry(key, t.getT1(), t.getT2(), t.getT3()));
    }

    private Mono<Object> fetchValue(RedisReactiveCommands<String, String> rx,
                                     String key, String type) {
        return switch (type) {
            case "string" -> rx.get(key).cast(Object.class);
            case "hash"   -> rx.hgetall(key).collectMap(kv -> kv.getKey(), kv -> kv.getValue()).cast(Object.class);
            case "list"   -> rx.lrange(key, 0, -1).collectList().cast(Object.class);
            case "set"    -> rx.smembers(key).collectList().cast(Object.class);
            // zrangeWithScores uses long start/end params in Lettuce 6.3.x (not Range<Long>)
            case "zset"   -> rx.zrangeWithScores(key, 0, -1)
                    .map(sv -> sv.getValue() + ":" + sv.getScore())
                    .collectList()
                    .cast(Object.class);
            default       -> Mono.<Object>just(type);
        };
    }
}
