package com.streamdiff.stream;

public record GroupInfo(
        String name,
        String lastDeliveredId,
        long pelCount,
        long consumers,
        Long lag,       // null when Redis < 7.0 or not tracked server-side
        String health   // "green" | "amber" | "red"
) {}
