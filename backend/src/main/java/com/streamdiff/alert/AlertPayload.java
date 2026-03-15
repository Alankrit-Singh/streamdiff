package com.streamdiff.alert;

import java.time.Instant;

public record AlertPayload(
        String alert,
        String connection,
        String stream,
        String group,
        long pendingCount,
        String oldestPendingAge,
        Instant detectedAt
) {}
