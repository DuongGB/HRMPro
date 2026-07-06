package com.hrmpro.module.ai.service;

import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.entity.AiAuditLog;
import com.hrmpro.module.ai.repository.AiAuditLogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("AiAuditService Unit Tests")
class AiAuditServiceTest {

    private final AiAuditLogRepository auditLogRepository = mock(AiAuditLogRepository.class);
    private final AiAuditService auditService = new AiAuditService(auditLogRepository, new AiDataMaskingService());

    @Test
    @DisplayName("recordSuccess persists request metadata and token counts")
    void recordSuccess_PersistsMetadata() {
        AiGenerationRequest request = request();
        AiGenerationResult result = AiGenerationResult.builder()
                .content("Generated content")
                .finishReason("STOP")
                .inputTokens(20)
                .outputTokens(30)
                .provider("mock")
                .model("mock-model")
                .build();

        auditService.recordSuccess(request, result, 123L);

        ArgumentCaptor<AiAuditLog> captor = ArgumentCaptor.forClass(AiAuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AiAuditLog saved = captor.getValue();
        assertThat(saved.getRequestType()).isEqualTo("PERFORMANCE_REVIEW");
        assertThat(saved.getRequesterEmployeeId()).isEqualTo(10L);
        assertThat(saved.getFeatureName()).isEqualTo("performance-review");
        assertThat(saved.getProvider()).isEqualTo("mock");
        assertThat(saved.getModel()).isEqualTo("mock-model");
        assertThat(saved.getStatus()).isEqualTo("SUCCESS");
        assertThat(saved.getInputTokens()).isEqualTo(20);
        assertThat(saved.getOutputTokens()).isEqualTo(30);
        assertThat(saved.getLatencyMs()).isEqualTo(123L);
    }

    @Test
    @DisplayName("recordFailure redacts sensitive error message")
    void recordFailure_RedactsSensitiveErrorMessage() {
        AiGenerationRequest request = request();
        RuntimeException error = new RuntimeException("Provider failed for john.doe@example.com and +84 912 345 678");

        auditService.recordFailure(request, error, 55L);

        ArgumentCaptor<AiAuditLog> captor = ArgumentCaptor.forClass(AiAuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AiAuditLog saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo("FAILURE");
        assertThat(saved.getErrorMessage())
                .contains("[EMAIL]", "[PHONE]")
                .doesNotContain("john.doe@example.com")
                .doesNotContain("+84 912 345 678");
    }

    private AiGenerationRequest request() {
        return AiGenerationRequest.builder()
                .type("PERFORMANCE_REVIEW")
                .featureName("performance-review")
                .prompt("Employee name: John Doe")
                .requesterEmployeeId(10L)
                .requesterRole("MANAGER")
                .allowedRoles(Set.of("MANAGER", "HR_ADMIN"))
                .build();
    }
}
