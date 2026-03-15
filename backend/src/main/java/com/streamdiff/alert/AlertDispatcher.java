package com.streamdiff.alert;

import com.streamdiff.health.HealthSample;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AlertDispatcher {

    private static final Logger log = LoggerFactory.getLogger(AlertDispatcher.class);
    private static final Duration COOLDOWN = Duration.ofMinutes(5);

    private final WebClient webClient;
    private final ConcurrentHashMap<String, AlertConfig> configs     = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant>     lastAlerted = new ConcurrentHashMap<>();

    public AlertDispatcher(WebClient alertWebClient) {
        this.webClient = alertWebClient;
    }

    public void configure(String connectionName, AlertConfig config) {
        configs.put(connectionName, config);
    }

    public AlertConfig getConfig(String connectionName) {
        return configs.get(connectionName);
    }

    public void removeConfig(String connectionName) {
        configs.remove(connectionName);
    }

    /** Called by HealthSampler on every sample — determines whether to fire a webhook. */
    public void evaluate(HealthSample sample) {
        AlertConfig cfg = configs.get(sample.connection());
        if (cfg == null) return;

        String dedupeKey = sample.connection() + "/" + sample.stream() + "/" + sample.group();
        Instant now  = Instant.now();
        Instant last = lastAlerted.getOrDefault(dedupeKey, Instant.EPOCH);
        if (Duration.between(last, now).compareTo(COOLDOWN) < 0) return; // in cooldown

        String alertType = null;
        if (sample.lag() > cfg.lagThreshold()) alertType = "CONSUMER_LAG";
        if (sample.stuck())                     alertType = "STREAM_STUCK";
        if (alertType == null) return;

        lastAlerted.put(dedupeKey, now);

        AlertPayload payload = new AlertPayload(
                alertType,
                sample.connection(),
                sample.stream(),
                sample.group(),
                sample.pelCount(),
                sample.pelCount() + " messages",
                now
        );

        fireWebhook(cfg.webhookUrl(), payload);
    }

    private void fireWebhook(String url, AlertPayload payload) {
        webClient.post()
                .uri(url)
                .bodyValue(payload)
                .retrieve()
                .toBodilessEntity()
                .onErrorResume(err -> {
                    log.error("Webhook POST to {} failed: {}", url, err.getMessage());
                    return Mono.empty();
                })
                .subscribe(); // fire-and-forget; must not block health sampling
    }
}
