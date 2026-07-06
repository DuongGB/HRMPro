package com.hrmpro.module.ai.service;

import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AiPromptService {

    private final AiProvider aiProvider;
    private final AiDataMaskingService maskingService;
    private final AiUsagePolicyService usagePolicyService;
    private final AiAuditService auditService;

    public AiGenerationResult generate(AiGenerationRequest request) {
        AiGenerationRequest maskedRequest = request.toBuilder()
                .prompt(maskingService.maskSensitiveText(request.prompt()))
                .build();
        long startedAt = System.nanoTime();

        try {
            usagePolicyService.validate(maskedRequest);
            AiGenerationResult result = aiProvider.generate(maskedRequest);
            auditService.recordSuccess(maskedRequest, result, elapsedMillis(startedAt));
            return result;
        } catch (RuntimeException ex) {
            auditService.recordFailure(maskedRequest, ex, elapsedMillis(startedAt));
            throw ex;
        }
    }

    private long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
