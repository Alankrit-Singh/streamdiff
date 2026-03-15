package com.streamdiff.pubsub;

import jakarta.validation.constraints.NotBlank;

public record PublishRequest(
        @NotBlank String channel,
        @NotBlank String message
) {}
