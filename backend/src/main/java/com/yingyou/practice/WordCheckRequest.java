package com.yingyou.practice;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record WordCheckRequest(
        @NotNull Long revision,
        @NotNull UUID itemId,
        @NotNull Integer wordIndex,
        String text
) {
}
