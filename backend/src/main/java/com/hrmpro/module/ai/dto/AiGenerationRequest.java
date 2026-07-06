package com.hrmpro.module.ai.dto;

import lombok.Builder;

import java.util.Map;
import java.util.Set;

@Builder(toBuilder = true)
public record AiGenerationRequest(
        String type,
        String featureName,
        String prompt,
        Long requesterEmployeeId,
        String requesterRole,
        Set<String> allowedRoles,
        String provider,
        String model,
        Map<String, Object> metadata
) {
}
