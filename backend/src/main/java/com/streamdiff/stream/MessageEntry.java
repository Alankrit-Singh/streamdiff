package com.streamdiff.stream;

import java.util.Map;

public record MessageEntry(
        String id,
        Map<String, String> body
) {}
