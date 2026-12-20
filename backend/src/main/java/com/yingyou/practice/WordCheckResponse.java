package com.yingyou.practice;

import java.util.UUID;

public record WordCheckResponse(
        long revision,
        UUID itemId,
        int wordIndex,
        boolean correct
) {
}
