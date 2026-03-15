package com.streamdiff.stream;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AckRequest(
        @NotBlank String group,
        @NotEmpty List<String> ids
) {}
