package com.hrmpro.module.ai.service;

import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.entity.AiAuditLog;
import com.hrmpro.module.ai.repository.AiAuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AiAuditService {

    private static final int MAX_ERROR_LENGTH = 1_000;

    private final AiAuditLogRepository auditLogRepository;
    private final AiDataMaskingService maskingService;

    public void recordSuccess(AiGenerationRequest request, AiGenerationResult result, Long latencyMs) {
        auditLogRepository.save(AiAuditLog.builder()
                .requestType(request.type())
                .requesterEmployeeId(request.requesterEmployeeId())
                .featureName(request.featureName())
                .provider(result.provider())
                .model(result.model())
                .status("SUCCESS")
                .inputTokens(result.inputTokens())
                .outputTokens(result.outputTokens())
                .latencyMs(latencyMs)
                .build());
    }

    public void recordFailure(AiGenerationRequest request, Throwable error, Long latencyMs) {
        auditLogRepository.save(AiAuditLog.builder()
                .requestType(request.type())
                .requesterEmployeeId(request.requesterEmployeeId())
                .featureName(request.featureName())
                .provider(request.provider())
                .model(request.model())
                .status("FAILURE")
                .latencyMs(latencyMs)
                .errorMessage(redactError(error))
                .build());
    }

    private String redactError(Throwable error) {
        String message = error == null ? "Unknown AI provider failure" : error.getMessage();
        String masked = maskingService.maskSensitiveText(message == null ? error.getClass().getSimpleName() : message);
        if (masked != null && masked.length() > MAX_ERROR_LENGTH) {
            return masked.substring(0, MAX_ERROR_LENGTH);
        }
        return masked;
    }
}
