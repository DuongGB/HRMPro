package com.hrmpro.module.ai.dto;

import java.time.LocalDateTime;

public record AiAuditDto(
        Long id,
        String requestType,
        Long requesterEmployeeId,
        String featureName,
        String provider,
        String model,
        String status,
        Integer inputTokens,
        Integer outputTokens,
        Long latencyMs,
        String errorMessage,
        LocalDateTime createdAt
) {
}
