package com.hrmpro.module.ai.service;

import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.common.exception.AppException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatus;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@DisplayName("AiPromptService Unit Tests")
class AiPromptServiceTest {

    @Test
    @DisplayName("Spring context creates AiPromptService with primary and fallback providers")
    void springContext_CreatesAiPromptServiceWithFallbackProvider() {
        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withBean(AiProvider.class, () -> request -> AiGenerationResult.builder()
                        .content("Primary generated content")
                        .finishReason("STOP")
                        .provider("primary")
                        .model("primary-model")
                        .build())
                .withBean("fallbackAiProvider", AiProvider.class, () -> request -> AiGenerationResult.builder()
                        .content("Fallback generated content")
                        .finishReason("FALLBACK")
                        .provider("fallback")
                        .model("fallback-model")
                        .build())
                .withBean(AiDataMaskingService.class)
                .withBean(AiUsagePolicyService.class, () -> mock(AiUsagePolicyService.class))
                .withBean(AiAuditService.class, () -> mock(AiAuditService.class))
                .withBean(AiPromptService.class);

        contextRunner.run(context -> assertThat(context).hasSingleBean(AiPromptService.class));
    }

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

    @Test
    @DisplayName("generate falls back to deterministic provider when primary provider fails")
    void generate_PrimaryProviderFailureUsesFallbackProvider() {
        AiProvider primaryProvider = request -> {
            throw new RuntimeException("provider timeout");
        };
        AtomicReference<AiGenerationRequest> fallbackRequest = new AtomicReference<>();
        AiProvider fallbackProvider = request -> {
            fallbackRequest.set(request);
            return AiGenerationResult.builder()
                    .content("Deterministic fallback draft")
                    .finishReason("FALLBACK")
                    .inputTokens(3)
                    .outputTokens(6)
                    .provider("mock")
                    .model("mock-model")
                    .build();
        };
        AiUsagePolicyService usagePolicyService = mock(AiUsagePolicyService.class);
        AiAuditService auditService = mock(AiAuditService.class);
        AiPromptService promptService = new AiPromptService(
                primaryProvider,
                fallbackProvider,
                new AiDataMaskingService(),
                usagePolicyService,
                auditService
        );
        AiGenerationRequest request = AiGenerationRequest.builder()
                .type("JD_GENERATOR")
                .featureName("jd-generator")
                .prompt("Generate JD for recruiter@example.com")
                .requesterEmployeeId(11L)
                .requesterRole("RECRUITER")
                .allowedRoles(Set.of("RECRUITER"))
                .build();

        AiGenerationResult result = promptService.generate(request);

        assertThat(result.content()).isEqualTo("Deterministic fallback draft");
        assertThat(result.finishReason()).isEqualTo("FALLBACK");
        assertThat(fallbackRequest.get().prompt()).contains("[EMAIL]");
        verify(auditService).recordFailure(any(AiGenerationRequest.class), any(RuntimeException.class), any(Long.class));
        verify(auditService).recordSuccess(any(AiGenerationRequest.class), any(AiGenerationResult.class), any(Long.class));
    }

    @Test
    @DisplayName("generate does not fallback when usage policy rejects the request")
    void generate_PolicyFailureDoesNotUseFallbackProvider() {
        AiProvider primaryProvider = mock(AiProvider.class);
        AiProvider fallbackProvider = mock(AiProvider.class);
        AiUsagePolicyService usagePolicyService = mock(AiUsagePolicyService.class);
        AiAuditService auditService = mock(AiAuditService.class);
        doThrow(new AppException("Tính năng AI đang tắt", HttpStatus.FORBIDDEN))
                .when(usagePolicyService)
                .validate(any(AiGenerationRequest.class));
        AiPromptService promptService = new AiPromptService(
                primaryProvider,
                fallbackProvider,
                new AiDataMaskingService(),
                usagePolicyService,
                auditService
        );
        AiGenerationRequest request = AiGenerationRequest.builder()
                .type("JD_GENERATOR")
                .featureName("jd-generator")
                .prompt("Generate JD")
                .requesterEmployeeId(11L)
                .requesterRole("EMPLOYEE")
                .allowedRoles(Set.of("RECRUITER"))
                .build();

        assertThatThrownBy(() -> promptService.generate(request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Tính năng AI đang tắt");

        verify(primaryProvider, never()).generate(any(AiGenerationRequest.class));
        verify(fallbackProvider, never()).generate(any(AiGenerationRequest.class));
        verify(auditService).recordFailure(any(AiGenerationRequest.class), any(AppException.class), any(Long.class));
    }
}
