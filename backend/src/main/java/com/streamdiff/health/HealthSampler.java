package com.streamdiff.health;

import com.streamdiff.alert.AlertDispatcher;
import com.streamdiff.connection.ConnectionRegistry;
import com.streamdiff.otel.OtelExporter;
import io.lettuce.core.KeyScanArgs;
import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class HealthSampler {

    private static final Logger log = LoggerFactory.getLogger(HealthSampler.class);

    private final ConnectionRegistry registry;
    private final SampleBroadcaster  broadcaster;
    private final AlertDispatcher    alertDispatcher;
    private final OtelExporter       otelExporter;
    private final Duration           sampleInterval;

    private final ConcurrentHashMap<String, Disposable> samplerLoops = new ConcurrentHashMap<>();

    public HealthSampler(ConnectionRegistry registry,
                         SampleBroadcaster broadcaster,
                         AlertDispatcher alertDispatcher,
                         OtelExporter otelExporter,
                         @Value("${streamdiff.health.sample-interval:5s}") Duration sampleInterval) {
        this.registry        = registry;
        this.broadcaster     = broadcaster;
        this.alertDispatcher = alertDispatcher;
        this.otelExporter    = otelExporter;
        this.sampleInterval  = sampleInterval;
    }

    /** Start a periodic sampling loop for the named connection. Idempotent. */
    public void startSampling(String connectionName) {
        if (samplerLoops.containsKey(connectionName)) return;

        Disposable loop = Flux.interval(sampleInterval)
                .flatMap(tick -> sampleAll(connectionName))
                .doOnNext(sample -> {
                    broadcaster.emit(connectionName, sample);
                    otelExporter.record(sample);
                    alertDispatcher.evaluate(sample);
                })
                .onErrorContinue((err, obj) ->
                        log.warn("Health sample error for '{}'", connectionName, err))
                .subscribe();

        samplerLoops.put(connectionName, loop);
        log.info("Started health sampling for '{}'", connectionName);
    }

    /** Stop and dispose the sampling loop. */
    public void stopSampling(String connectionName) {
        Disposable loop = samplerLoops.remove(connectionName);
        if (loop != null) {
            loop.dispose();
            broadcaster.remove(connectionName);
            log.info("Stopped health sampling for '{}'", connectionName);
        }
    }

    // ── Private sampling ─────────────────────────────────────────────────────

    private Flux<HealthSample> sampleAll(String connectionName) {
        RedisReactiveCommands<String, String> rx;
        try {
            rx = registry.reactive(connectionName);
        } catch (Exception e) {
            return Flux.empty();
        }

        KeyScanArgs args = new KeyScanArgs().type("stream").limit(500);

        Instant tickTime = Instant.now();   // shared across all samples in this tick

        return rx.scan(args)
                .expand(cursor -> cursor.isFinished()
                        ? Mono.empty()
                        : rx.scan(cursor, args))
                .flatMapIterable(KeyScanCursor::getKeys)
                .distinct()
                .flatMap(streamKey -> sampleStream(connectionName, streamKey, tickTime, rx));
    }

    private Flux<HealthSample> sampleStream(String connectionName, String streamKey,
                                             Instant tickTime,
                                             RedisReactiveCommands<String, String> rx) {
        // xinfoGroups returns Flux<Object> (raw) in Lettuce 6.3.x
        return rx.xinfoGroups(streamKey)
                .map(this::parseRawGroup)
                .map(g -> toSample(connectionName, streamKey, tickTime, g))
                .onErrorResume(e -> {
                    log.debug("Could not sample stream '{}': {}", streamKey, e.getMessage());
                    return Mono.empty();
                });
    }

    private HealthSample toSample(String connectionName, String streamKey,
                                   Instant tickTime, RawGroup g) {
        long lag = g.lag() != null ? g.lag() : g.pending();
        return new HealthSample(
                connectionName, streamKey, g.name(),
                lag, g.pending(), g.consumers(),
                g.pending() > 0, 0.0, tickTime
        );
    }

    // ── Raw XINFO GROUPS parsing ──────────────────────────────────────────────

    private record RawGroup(String name, long pending, long consumers,
                             String lastDeliveredId, Long lag) {}

    @SuppressWarnings("unchecked")
    private RawGroup parseRawGroup(Object raw) {
        List<Object> entries = (List<Object>) raw;
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < entries.size(); i += 2) {
            map.put(String.valueOf(entries.get(i)), entries.get(i + 1));
        }
        Object lagRaw = map.get("lag");
        return new RawGroup(
                String.valueOf(map.getOrDefault("name", "")),
                toLong(map.getOrDefault("pending", 0L)),
                toLong(map.getOrDefault("consumers", 0L)),
                String.valueOf(map.getOrDefault("last-delivered-id", "0-0")),
                lagRaw != null ? toLong(lagRaw) : null
        );
    }

    private static long toLong(Object val) {
        if (val instanceof Number)  return ((Number) val).longValue();
        if (val instanceof String)  return Long.parseLong((String) val);
        return 0L;
    }
}
