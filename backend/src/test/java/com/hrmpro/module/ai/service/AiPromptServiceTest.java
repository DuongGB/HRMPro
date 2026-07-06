package com.hrmpro.module.ai.service;

import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("AiPromptService Unit Tests")
class AiPromptServiceTest {

    @Test
    @DisplayName("generate masks prompt before provider call and records success audit")
    void generate_MasksPromptBeforeProviderCall() {
        AtomicReference<AiGenerationRequest> providerRequest = new AtomicReference<>();
        AiProvider provider = request -> {
            providerRequest.set(request);
            return AiGenerationResult.builder()
                    .content("Mock generated content")
                    .finishReason("STOP")
                    .inputTokens(12)
                    .outputTokens(8)
                    .provider("mock")
                    .model("mock-model")
                    .build();
        };
        AiUsagePolicyService usagePolicyService = mock(AiUsagePolicyService.class);
        AiAuditService auditService = mock(AiAuditService.class);
        AiPromptService promptService = new AiPromptService(
                provider,
                new AiDataMaskingService(),
                usagePolicyService,
                auditService
        );
        AiGenerationRequest request = AiGenerationRequest.builder()
                .type("PERFORMANCE_REVIEW")
                .featureName("performance-review")
                .prompt("Employee name: John Doe\nEmail: john.doe@example.com\nSalary: 35,000,000 VND")
                .requesterEmployeeId(10L)
                .requesterRole("MANAGER")
                .allowedRoles(Set.of("MANAGER", "HR_ADMIN"))
                .build();

        AiGenerationResult result = promptService.generate(request);

        assertThat(result.content()).isEqualTo("Mock generated content");
        assertThat(providerRequest.get().prompt())
                .contains("[NAME]", "[EMAIL]", "[MONEY]")
                .doesNotContain("John Doe")
                .doesNotContain("john.doe@example.com")
                .doesNotContain("35,000,000");
        verify(usagePolicyService).validate(any(AiGenerationRequest.class));
        verify(auditService).recordSuccess(any(AiGenerationRequest.class), any(AiGenerationResult.class), any(Long.class));
    }
}
