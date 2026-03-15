package com.streamdiff.cache;

public record KeyValue(
        String key,
        String type,
        Object value,   // String | Map | List | Set depending on type
        long ttl
) {}
