package com.streamdiff.alert;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.time.Duration;

public record AlertConfig(
        String connectionName,
        @Positive long lagThreshold,
        Duration stuckThreshold,
        @NotBlank String webhookUrl
) {}
