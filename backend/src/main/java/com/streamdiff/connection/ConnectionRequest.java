package com.streamdiff.connection;

import jakarta.validation.constraints.NotBlank;

public record ConnectionRequest(
        @NotBlank String name,
        @NotBlank String url
) {}
