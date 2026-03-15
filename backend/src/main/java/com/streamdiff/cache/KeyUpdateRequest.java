package com.streamdiff.cache;

public record KeyUpdateRequest(
        String value,
        Long ttl    // null = leave TTL unchanged
) {}
