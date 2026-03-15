package com.streamdiff.pubsub;

import com.streamdiff.connection.ConnectionRegistry;
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection;
import io.lettuce.core.pubsub.api.reactive.RedisPubSubReactiveCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;

@Component
public class PubSubMonitor {

    private static final Logger log = LoggerFactory.getLogger(PubSubMonitor.class);

    private final ConnectionRegistry registry;

    public PubSubMonitor(ConnectionRegistry registry) {
        this.registry = registry;
    }

    /**
     * Subscribes to a channel and returns a Flux of messages as SSE.
     * Opens a dedicated StatefulRedisPubSubConnection per call —
     * a subscribed connection cannot issue other Redis commands (Redis protocol rule).
     * The connection is closed via doFinally when the SSE client disconnects.
     */
    public Flux<PubSubMessage> subscribe(String connectionName, String channel) {
        StatefulRedisPubSubConnection<String, String> conn =
                registry.client(connectionName).connectPubSub();
        RedisPubSubReactiveCommands<String, String> rx = conn.reactive();

        return rx.subscribe(channel)
                .thenMany(
                        conn.reactive()
                                .observeChannels()
                                .filter(msg -> msg.getChannel().equals(channel))
                                .map(msg -> new PubSubMessage(
                                        msg.getChannel(),
                                        msg.getMessage(),
                                        Instant.now()))
                )
                .doFinally(signal -> {
                    try { conn.close(); }
                    catch (Exception e) { log.warn("Error closing pubsub connection", e); }
                });
    }

    /** Pattern subscribe — e.g. "events:*". Connection closed on cancellation. */
    public Flux<PubSubMessage> psubscribe(String connectionName, String pattern) {
        StatefulRedisPubSubConnection<String, String> conn =
                registry.client(connectionName).connectPubSub();
        RedisPubSubReactiveCommands<String, String> rx = conn.reactive();

        return rx.psubscribe(pattern)
                .thenMany(
                        conn.reactive()
                                .observePatterns()
                                .filter(msg -> msg.getPattern().equals(pattern))
                                .map(msg -> new PubSubMessage(
                                        msg.getChannel(),
                                        msg.getMessage(),
                                        Instant.now()))
                )
                .doFinally(signal -> {
                    try { conn.close(); }
                    catch (Exception e) { log.warn("Error closing pubsub connection", e); }
                });
    }

    /** Publish via the shared regular connection — NOT the pubsub connection. */
    public Mono<Long> publish(String connectionName, String channel, String message) {
        return registry.reactive(connectionName).publish(channel, message);
    }
}
