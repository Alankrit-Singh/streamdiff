package com.streamdiff.connection;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ConnectionRegistry {

    private static final Logger log = LoggerFactory.getLogger(ConnectionRegistry.class);

    private final ConcurrentHashMap<String, ConnectionEntry> registry = new ConcurrentHashMap<>();

    /**
     * Validates the URL with a PING then stores the live connection.
     * Runs on boundedElastic because Lettuce's connect() is blocking.
     */
    public Mono<ConnectionEntry> register(ConnectionRequest req) {
        return Mono.fromCallable(() -> {
            RedisURI uri = RedisURI.create(req.url());
            uri.setTimeout(Duration.ofSeconds(5));

            RedisClient client = RedisClient.create(uri);
            StatefulRedisConnection<String, String> conn = client.connect();

            // Validate synchronously — acceptable once at registration time
            String pong = conn.sync().ping();
            if (!"PONG".equalsIgnoreCase(pong)) {
                conn.close();
                client.shutdown();
                throw new IllegalStateException("PING returned unexpected response: " + pong);
            }

            ConnectionEntry entry = new ConnectionEntry(
                    req.name(), req.url(), client, conn,
                    ConnectionStatus.CONNECTED, Instant.now()
            );
            registry.put(req.name(), entry);
            log.info("Registered connection '{}' → {}", req.name(), req.url());
            return entry;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Closes the Lettuce connection and shuts down the client.
     * Runs on boundedElastic because shutdown() is blocking.
     */
    public Mono<Void> deregister(String name) {
        return Mono.fromRunnable(() -> {
            ConnectionEntry entry = registry.remove(name);
            if (entry != null) {
                try {
                    entry.connection().close();
                    entry.client().shutdown();
                    log.info("Deregistered connection '{}'", name);
                } catch (Exception e) {
                    log.warn("Error closing connection '{}'", name, e);
                }
            }
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    /** Returns reactive commands for the named connection. */
    public RedisReactiveCommands<String, String> reactive(String name) {
        return Optional.ofNullable(registry.get(name))
                .map(e -> e.connection().reactive())
                .orElseThrow(() -> new NoSuchConnectionException(name));
    }

    /** Returns sync commands for one-off queries that don't need reactive composition. */
    public RedisCommands<String, String> sync(String name) {
        return Optional.ofNullable(registry.get(name))
                .map(e -> e.connection().sync())
                .orElseThrow(() -> new NoSuchConnectionException(name));
    }

    /** Returns the underlying RedisClient — needed by PubSubMonitor to open pubsub connections. */
    public RedisClient client(String name) {
        return Optional.ofNullable(registry.get(name))
                .map(ConnectionEntry::client)
                .orElseThrow(() -> new NoSuchConnectionException(name));
    }

    public boolean exists(String name) {
        return registry.containsKey(name);
    }

    public Collection<ConnectionEntry> list() {
        return Collections.unmodifiableCollection(registry.values());
    }
}
