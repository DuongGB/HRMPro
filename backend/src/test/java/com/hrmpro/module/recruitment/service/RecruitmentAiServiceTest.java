package com.hrmpro.module.recruitment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.recruitment.dto.GenerateJdRequest;
import com.hrmpro.module.recruitment.dto.GeneratedJdDto;
import com.hrmpro.module.recruitment.entity.JobPosting;
import com.hrmpro.module.recruitment.repository.JobPostingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecruitmentAiService Unit Tests")
class RecruitmentAiServiceTest {

    @Mock private AiPromptService aiPromptService;
    @Mock private AiDataMaskingService maskingService;
    @Mock private JobPostingRepository jobPostingRepository;

    private RecruitmentAiService recruitmentAiService;

    @BeforeEach
    void setUp() {
        recruitmentAiService = new RecruitmentAiService(
                aiPromptService,
                maskingService,
                jobPostingRepository,
                new ObjectMapper()
        );
    }

    @Test
    @DisplayName("generateJobDescription — tạo JD có cấu trúc và dùng example đã mask")
    void generateJobDescription_Success() {
        GenerateJdRequest request = new GenerateJdRequest(
                "Senior Java Developer",
                "Engineering",
                "Backend Engineer",
                "30.000.000 - 45.000.000 VND",
                2
        );
        JobPosting previousJob = JobPosting.builder()
                .title("Java Developer")
                .description("Employee name: Nguyen Van A owns payroll 50.000.000 VND")
                .requirements("Spring Boot, PostgreSQL")
                .build();

        when(jobPostingRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(previousJob));
        when(maskingService.maskSensitiveText(contains("Nguyen Van A"))).thenReturn("[MASKED_PREVIOUS_JD]");
        when(aiPromptService.generate(any(AiGenerationRequest.class))).thenReturn(AiGenerationResult.builder()
                .content("""
                        {
                          "description": "Xay dung va van hanh dich vu backend cho HRMPro.",
                          "requirements": "Thanh thao Java, Spring Boot va PostgreSQL.",
                          "suggestedTags": ["Java", "Spring Boot", "PostgreSQL"]
                        }
                        """)
                .finishReason("STOP")
                .inputTokens(120)
                .outputTokens(80)
                .provider("mock")
                .model("mock-model")
                .build());

        GeneratedJdDto result = recruitmentAiService.generateJobDescription(request, 7L, "RECRUITER");

        assertThat(result.description()).contains("backend");
        assertThat(result.requirements()).contains("Spring Boot");
        assertThat(result.suggestedTags()).containsExactly("Java", "Spring Boot", "PostgreSQL");

        ArgumentCaptor<AiGenerationRequest> requestCaptor = ArgumentCaptor.forClass(AiGenerationRequest.class);
        verify(aiPromptService).generate(requestCaptor.capture());
        AiGenerationRequest aiRequest = requestCaptor.getValue();
        assertThat(aiRequest.type()).isEqualTo("JD_GENERATOR");
        assertThat(aiRequest.featureName()).isEqualTo("jd-generator");
        assertThat(aiRequest.requesterEmployeeId()).isEqualTo(7L);
        assertThat(aiRequest.requesterRole()).isEqualTo("RECRUITER");
        assertThat(aiRequest.allowedRoles()).isEqualTo(Set.of("RECRUITER"));
        assertThat(aiRequest.prompt()).contains("Senior Java Developer", "Engineering", "[MASKED_PREVIOUS_JD]");
        assertThat(aiRequest.prompt()).doesNotContain("Nguyen Van A", "50.000.000");
    }

    @Test
    @DisplayName("generateJobDescription — reject title rỗng trước provider call")
    void generateJobDescription_BlankTitle_ThrowsBadRequestBeforeProviderCall() {
        GenerateJdRequest request = new GenerateJdRequest(
                " ",
                "Engineering",
                "Backend Engineer",
                "30.000.000 - 45.000.000 VND",
                2
        );

        assertThatThrownBy(() -> recruitmentAiService.generateJobDescription(request, 7L, "RECRUITER"))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(aiPromptService, jobPostingRepository);
    }

    @Test
    @DisplayName("generateJobDescription — reject department rỗng trước provider call")
    void generateJobDescription_BlankDepartment_ThrowsBadRequestBeforeProviderCall() {
        GenerateJdRequest request = new GenerateJdRequest(
                "Senior Java Developer",
                " ",
                "Backend Engineer",
                "30.000.000 - 45.000.000 VND",
                2
        );

        assertThatThrownBy(() -> recruitmentAiService.generateJobDescription(request, 7L, "RECRUITER"))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(aiPromptService, jobPostingRepository);
    }

    @Test
    @DisplayName("generateJobDescription — provider lỗi thì trả AppException có kiểm soát")
    void generateJobDescription_ProviderFailure_PropagatesControlledError() {
        GenerateJdRequest request = new GenerateJdRequest(
                "Senior Java Developer",
                "Engineering",
                "Backend Engineer",
                null,
                2
        );

        when(jobPostingRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(aiPromptService.generate(any(AiGenerationRequest.class)))
                .thenThrow(new AppException("AI provider timeout", HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> recruitmentAiService.generateJobDescription(request, 7L, "RECRUITER"))
                .isInstanceOf(AppException.class)
                .hasMessage("AI provider timeout")
                .extracting(ex -> ((AppException) ex).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    @DisplayName("generateJobDescription — response không đúng JSON thì trả BAD_GATEWAY")
    void generateJobDescription_InvalidProviderJson_ThrowsBadGateway() {
        GenerateJdRequest request = new GenerateJdRequest(
                "Senior Java Developer",
                "Engineering",
                "Backend Engineer",
                null,
                2
        );

        when(jobPostingRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(aiPromptService.generate(any(AiGenerationRequest.class))).thenReturn(AiGenerationResult.builder()
                .content("plain text response")
                .finishReason("STOP")
                .provider("mock")
                .model("mock-model")
                .build());

        assertThatThrownBy(() -> recruitmentAiService.generateJobDescription(request, 7L, "RECRUITER"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("không đúng định dạng")
                .extracting(ex -> ((AppException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
    }
}
