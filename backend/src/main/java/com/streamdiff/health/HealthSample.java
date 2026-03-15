package com.streamdiff.health;

import java.time.Instant;

public record HealthSample(
        String connection,
        String stream,
        String group,
        long lag,
        long pelCount,
        long consumerCount,
        boolean stuck,
        double throughputPerSec,
        Instant sampledAt
) {}
