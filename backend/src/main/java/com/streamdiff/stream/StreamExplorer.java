package com.streamdiff.stream;

import com.streamdiff.connection.ConnectionRegistry;
import io.lettuce.core.KeyScanArgs;
import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.Limit;
import io.lettuce.core.Range;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class StreamExplorer {

    private final ConnectionRegistry registry;

    public StreamExplorer(ConnectionRegistry registry) {
        this.registry = registry;
    }

    /**
     * Lists all Redis Stream keys using KeyScanArgs.type("stream") — lets Redis
     * do the filtering server-side, eliminating per-key TYPE round-trips.
     * Supports optional limit for pagination.
     */
    public Flux<StreamSummary> listStreams(String connectionName, int limit) {
        RedisReactiveCommands<String, String> rx = registry.reactive(connectionName);
        KeyScanArgs args = new KeyScanArgs().type("stream").limit(500);

        return rx.scan(args)
                .expand(cursor -> cursor.isFinished()
                        ? Mono.empty()
                        : rx.scan(cursor, args))
                .flatMapIterable(KeyScanCursor::getKeys)
                .distinct()
                .take(limit)
                .flatMap(key -> streamSummary(rx, key));
    }

    /** Consumer groups for a stream. */
    public Mono<List<GroupInfo>> listGroups(String connectionName, String streamKey) {
        RedisReactiveCommands<String, String> rx = registry.reactive(connectionName);
        // In Lettuce 6.3.x, xinfoGroups() returns Flux<Object> (raw multi-bulk).
        // Each emitted Object is a List<Object> with alternating key-value fields.
        return rx.xinfoGroups(streamKey)
                .map(this::parseRawGroup)
                .collectList();
    }

    /** Browse messages. Pass "-"/"+" or specific IDs for range. */
    public Flux<MessageEntry> browseMessages(String connectionName, String streamKey,
                                              String from, String to, int count) {
        RedisReactiveCommands<String, String> rx = registry.reactive(connectionName);
        Range<String> range = Range.create(
                from == null || from.isBlank() ? "-" : from,
                to   == null || to.isBlank()   ? "+" : to
        );
        return rx.xrange(streamKey, range, Limit.create(0, count))
                .map(msg -> new MessageEntry(msg.getId(), msg.getBody()));
    }

    /**
     * Returns pending-message summary per consumer from XPENDING.
     * (Extended XPENDING for individual message IDs requires XPendingArgs which
     * is not reliably available across Lettuce 6.3.x minor versions.)
     */
    public Flux<PendingEntry> listPending(String connectionName, String streamKey,
                                          String group, int count) {
        RedisReactiveCommands<String, String> rx = registry.reactive(connectionName);
        return rx.xpending(streamKey, group)
                .flatMapIterable(summary ->
                        summary.getConsumerMessageCount().entrySet())
                .map(e -> new PendingEntry(
                        "-",
                        e.getKey(),    // consumer name
                        0L,
                        e.getValue()   // pending count for that consumer (used as idleMillis field)
                ))
                .take(count);
    }

    /** Acknowledges messages. Returns count of acknowledged messages. */
    public Mono<Long> ack(String connectionName, String streamKey, String group,
                          List<String> ids) {
        RedisReactiveCommands<String, String> rx = registry.reactive(connectionName);
        return rx.xack(streamKey, group, ids.toArray(new String[0]));
    }

    // ── Private helpers ──────────────────────────────────────────────────

    private Mono<StreamSummary> streamSummary(RedisReactiveCommands<String, String> rx,
                                               String key) {
        return Mono.zip(
                        rx.xlen(key),
                        rx.xinfoGroups(key).count()
                )
                .map(t -> new StreamSummary(key, t.getT1(), t.getT2().intValue(), null, null))
                .onErrorResume(e -> Mono.just(new StreamSummary(key, 0L, 0, null, null)));
    }

    /**
     * Parses the raw Lettuce XINFO GROUPS entry.
     * Each group is emitted as a List<Object> of alternating field-name / field-value pairs.
     */
    @SuppressWarnings("unchecked")
    private GroupInfo parseRawGroup(Object raw) {
        List<Object> entries = (List<Object>) raw;
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < entries.size(); i += 2) {
            map.put(String.valueOf(entries.get(i)), entries.get(i + 1));
        }
        long pel    = toLong(map.getOrDefault("pending", 0L));
        Object lagRaw = map.get("lag");
        Long lag    = lagRaw != null ? toLong(lagRaw) : null;

        return new GroupInfo(
                String.valueOf(map.getOrDefault("name", "")),
                String.valueOf(map.getOrDefault("last-delivered-id", "0-0")),
                pel,
                toLong(map.getOrDefault("consumers", 0L)),
                lag,
                healthColor(lag != null ? lag : pel)
        );
    }

    private String healthColor(long lag) {
        if (lag < 100)  return "green";
        if (lag < 1000) return "amber";
        return "red";
    }

    private static long toLong(Object val) {
        if (val instanceof Number)  return ((Number) val).longValue();
        if (val instanceof String)  return Long.parseLong((String) val);
        return 0L;
    }
}
