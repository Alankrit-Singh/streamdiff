package com.streamdiff.health;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-connection event bus. The HealthSampler emits into these sinks;
 * the HealthController (SSE) and OtelExporter subscribe to them.
 */
@Component
public class SampleBroadcaster {

    private final ConcurrentHashMap<String, Sinks.Many<HealthSample>> sinks =
            new ConcurrentHashMap<>();

    public Sinks.Many<HealthSample> sinkFor(String connectionName) {
        return sinks.computeIfAbsent(connectionName, k ->
                Sinks.many().multicast().onBackpressureBuffer(256, false));
    }

    public void emit(String connectionName, HealthSample sample) {
        Sinks.Many<HealthSample> sink = sinks.get(connectionName);
        if (sink != null) {
            sink.tryEmitNext(sample);
        }
    }

    public Flux<HealthSample> streamFor(String connectionName) {
        return sinkFor(connectionName).asFlux();
    }

    public void remove(String connectionName) {
        Sinks.Many<HealthSample> sink = sinks.remove(connectionName);
        if (sink != null) {
            sink.tryEmitComplete();
        }
    }
}
