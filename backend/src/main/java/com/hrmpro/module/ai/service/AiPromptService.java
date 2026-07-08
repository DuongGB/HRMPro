package com.hrmpro.module.ai.service;

import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class AiPromptService {

    private final AiProvider aiProvider;
    private final AiProvider fallbackProvider;
    private final AiDataMaskingService maskingService;
    private final AiUsagePolicyService usagePolicyService;
    private final AiAuditService auditService;

    @Autowired
    public AiPromptService(
            AiProvider aiProvider,
            @Qualifier("fallbackAiProvider") AiProvider fallbackProvider,
            AiDataMaskingService maskingService,
            AiUsagePolicyService usagePolicyService,
            AiAuditService auditService
    ) {
        this.aiProvider = aiProvider;
        this.fallbackProvider = fallbackProvider;
        this.maskingService = maskingService;
        this.usagePolicyService = usagePolicyService;
        this.auditService = auditService;
    }

    public AiPromptService(
            AiProvider aiProvider,
            AiDataMaskingService maskingService,
            AiUsagePolicyService usagePolicyService,
            AiAuditService auditService
    ) {
        this(aiProvider, null, maskingService, usagePolicyService, auditService);
    }

    public AiGenerationResult generate(AiGenerationRequest request) {
        AiGenerationRequest maskedRequest = request.toBuilder()
                .prompt(maskingService.maskSensitiveText(request.prompt()))
                .build();

        try {
            usagePolicyService.validate(maskedRequest);
        } catch (RuntimeException ex) {
            auditService.recordFailure(maskedRequest, ex, 0L);
            throw ex;
        }

        return generateWithFallback(maskedRequest);
    }

    private AiGenerationResult generateWithFallback(AiGenerationRequest maskedRequest) {
        long startedAt = System.nanoTime();
        try {
            AiGenerationResult result = aiProvider.generate(maskedRequest);
            auditService.recordSuccess(maskedRequest, result, elapsedMillis(startedAt));
            return result;
        } catch (RuntimeException ex) {
            auditService.recordFailure(maskedRequest, ex, elapsedMillis(startedAt));
            if (fallbackProvider == null) {
                throw ex;
            }
            return generateFallback(maskedRequest);
        }
    }

    private AiGenerationResult generateFallback(AiGenerationRequest maskedRequest) {
        long startedAt = System.nanoTime();
        try {
            AiGenerationResult result = fallbackProvider.generate(maskedRequest);
            auditService.recordSuccess(maskedRequest, result, elapsedMillis(startedAt));
            return result;
        } catch (RuntimeException fallbackEx) {
            auditService.recordFailure(maskedRequest, fallbackEx, elapsedMillis(startedAt));
            throw fallbackEx;
        }
    }

    private long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
