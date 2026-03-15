package com.streamdiff.stream;

public record PendingEntry(
        String id,
        String consumer,
        long redeliveryCount,
        long idleMillis
) {}
