package com.hrmpro.module.ai.service;

import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.config.AiProperties;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.repository.AiAuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("AiUsagePolicyService Unit Tests")
class AiUsagePolicyServiceTest {

    private AiProperties properties;
    private AiAuditLogRepository auditLogRepository;
    private AiUsagePolicyService usagePolicyService;

    @BeforeEach
    void setUp() {
        properties = new AiProperties();
        properties.setEnabled(true);
        properties.setMaxInputChars(40);
        properties.setDailyUserLimit(2);
        properties.getFeatures().put("jd-generator", true);

        auditLogRepository = mock(AiAuditLogRepository.class);
        usagePolicyService = new AiUsagePolicyService(properties, auditLogRepository);
    }

    @Test
    @DisplayName("validate throws when global AI switch is disabled")
    void validate_DisabledGlobalSwitch_Throws() {
        properties.setEnabled(false);

        assertThatThrownBy(() -> usagePolicyService.validate(validRequest()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("AI đang tắt");
    }

    @Test
    @DisplayName("validate throws when feature flag is disabled")
    void validate_DisabledFeature_Throws() {
        properties.getFeatures().put("jd-generator", false);

        assertThatThrownBy(() -> usagePolicyService.validate(validRequest()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Tính năng AI đang tắt");
    }

    @Test
    @DisplayName("validate throws when requester role is unsupported")
    void validate_UnsupportedRole_Throws() {
        AiGenerationRequest request = validRequest().toBuilder()
                .requesterRole("EMPLOYEE")
                .allowedRoles(Set.of("RECRUITER"))
                .build();

        assertThatThrownBy(() -> usagePolicyService.validate(request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Vai trò người dùng không được phép sử dụng AI");
    }

    @Test
    @DisplayName("validate throws when prompt is too large")
    void validate_PromptTooLarge_Throws() {
        AiGenerationRequest request = validRequest().toBuilder()
                .prompt("x".repeat(41))
                .build();

        assertThatThrownBy(() -> usagePolicyService.validate(request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Nội dung yêu cầu AI quá dài");
    }

    @Test
    @DisplayName("validate throws when daily user quota is exceeded")
    void validate_DailyQuotaExceeded_Throws() {
        when(auditLogRepository.countByRequesterEmployeeIdAndCreatedAtAfter(eq(10L), any()))
                .thenReturn(2L);

        assertThatThrownBy(() -> usagePolicyService.validate(validRequest()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Đã vượt hạn mức AI trong ngày");
    }

    private AiGenerationRequest validRequest() {
        return AiGenerationRequest.builder()
                .type("JD_GENERATOR")
                .featureName("jd-generator")
                .prompt("Generate a job description")
                .requesterEmployeeId(10L)
                .requesterRole("RECRUITER")
                .allowedRoles(Set.of("RECRUITER"))
                .build();
    }
}
