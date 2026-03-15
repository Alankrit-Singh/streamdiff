package com.streamdiff.stream;

public record StreamSummary(
        String name,
        long length,
        int groups,
        String firstEntryId,
        String lastEntryId
) {}
