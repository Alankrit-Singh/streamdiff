package com.streamdiff.connection;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;

import java.time.Instant;

public record ConnectionEntry(
        String name,
        String url,
        RedisClient client,
        StatefulRedisConnection<String, String> connection,
        ConnectionStatus status,
        Instant connectedAt
) {}
