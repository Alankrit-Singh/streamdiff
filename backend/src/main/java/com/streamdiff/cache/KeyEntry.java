package com.streamdiff.cache;

public record KeyEntry(
        String key,
        String type,
        long ttl,
        long memoryBytes
) {}
