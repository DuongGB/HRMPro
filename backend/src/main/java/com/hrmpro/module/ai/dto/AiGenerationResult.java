package com.hrmpro.module.ai.dto;

import lombok.Builder;

@Builder
public record AiGenerationResult(
        String content,
        String finishReason,
        Integer inputTokens,
        Integer outputTokens,
        String provider,
        String model
) {
}
