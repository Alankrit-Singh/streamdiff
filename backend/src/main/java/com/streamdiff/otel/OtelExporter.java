package com.streamdiff.otel;

import com.streamdiff.health.HealthSample;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Records HealthSample metrics into Micrometer, which is backed by the OTLP registry
 * (configured via management.metrics.export.otlp in application.yml).
 *
 * Uses DistributionSummary so the OTLP backend receives histogram data, matching
 * the OpenTelemetry histogram semantic described in the README.
 */
@Component
public class OtelExporter {

    private final MeterRegistry meterRegistry;
    private final ConcurrentHashMap<String, DistributionSummary> lagSummaries =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, DistributionSummary> pelSummaries =
            new ConcurrentHashMap<>();

    public OtelExporter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void record(HealthSample sample) {
        String key = key(sample);
        lagSummary(key, sample).record(sample.lag());
        pelSummary(key, sample).record(sample.pelCount());
    }

    private DistributionSummary lagSummary(String key, HealthSample s) {
        return lagSummaries.computeIfAbsent(key, k ->
                DistributionSummary.builder("streamdiff.consumer.lag")
                        .tag("connection", s.connection())
                        .tag("stream",     s.stream())
                        .tag("group",      s.group())
                        .baseUnit("messages")
                        .publishPercentiles(0.5, 0.95, 0.99)
                        .register(meterRegistry));
    }

    private DistributionSummary pelSummary(String key, HealthSample s) {
        return pelSummaries.computeIfAbsent(key + ".pel", k ->
                DistributionSummary.builder("streamdiff.consumer.pending")
                        .tag("connection", s.connection())
                        .tag("stream",     s.stream())
                        .tag("group",      s.group())
                        .baseUnit("messages")
                        .register(meterRegistry));
    }

    private String key(HealthSample s) {
        return s.connection() + "|" + s.stream() + "|" + s.group();
    }
}
