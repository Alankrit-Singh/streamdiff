package com.streamdiff.pubsub;

import java.time.Instant;

public record PubSubMessage(
        String channel,
        String message,
        Instant receivedAt
) {}
