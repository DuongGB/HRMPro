package com.hrmpro.module.recruitment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.common.service.MinioService;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.recruitment.entity.Application;
import com.hrmpro.module.recruitment.entity.JobPosting;
import com.hrmpro.module.recruitment.repository.ApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ResumeScreeningService Unit Tests")
class ResumeScreeningServiceTest {

    @Mock private ApplicationRepository applicationRepository;
    @Mock private MinioService minioService;
    @Mock private AiPromptService aiPromptService;
    @Mock private AiDataMaskingService maskingService;

    private ResumeScreeningService resumeScreeningService;

    @BeforeEach
    void setUp() {
        resumeScreeningService = new ResumeScreeningService(
                applicationRepository,
                minioService,
                aiPromptService,
                maskingService,
                new ObjectMapper()
        );
    }

    @Test
    @DisplayName("screenApplication parses CV, masks prompt, persists score and recommendation")
    void screenApplication_Success() {
        JobPosting job = JobPosting.builder()
                .id(5L)
                .title("Senior Java Developer")
                .requirements("Java, Spring Boot, PostgreSQL")
                .build();
        Application application = Application.builder()
                .id(101L)
                .jobPosting(job)
                .candidateName("Nguyen Van A")
                .candidateEmail("candidate@example.com")
                .candidatePhone("0901234567")
                .cvUrl("resumes/candidate-101.pdf")
                .build();

        when(applicationRepository.findById(101L)).thenReturn(Optional.of(application));
        when(minioService.getObjectStream("resumes", "candidate-101.pdf"))
                .thenReturn(new ByteArrayInputStream("""
                        Candidate name: Nguyen Van A
                        Email: candidate@example.com
                        Phone: 0901234567
                        Skills: Java, Spring Boot, PostgreSQL
                        """.getBytes(StandardCharsets.UTF_8)));
        when(maskingService.maskSensitiveText(any(String.class))).thenAnswer(invocation -> invocation.getArgument(0, String.class)
                .replace("Nguyen Van A", "[NAME]")
                .replace("candidate@example.com", "[EMAIL]")
                .replace("0901234567", "[PHONE]"));
        when(aiPromptService.generate(any(AiGenerationRequest.class))).thenReturn(AiGenerationResult.builder()
                .content("""
                        {
                          "score": 88,
                          "recommendation": "STRONG_MATCH",
                          "skills": ["Java", "Spring Boot", "PostgreSQL"],
                          "summary": "Ung vien phu hop voi yeu cau backend."
                        }
                        """)
                .finishReason("STOP")
                .provider("mock")
                .model("mock-model")
                .build());
        when(applicationRepository.save(any(Application.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Application result = resumeScreeningService.screenApplication(101L, 7L, "RECRUITER");

        assertThat(result.getAiMatchScore()).isEqualTo(88);
        assertThat(result.getAiRecommendation()).isEqualTo("STRONG_MATCH");
        assertThat(result.getAiAnalysis()).contains("Spring Boot", "Ung vien phu hop");

        ArgumentCaptor<AiGenerationRequest> requestCaptor = ArgumentCaptor.forClass(AiGenerationRequest.class);
        verify(aiPromptService).generate(requestCaptor.capture());
        AiGenerationRequest aiRequest = requestCaptor.getValue();
        assertThat(aiRequest.type()).isEqualTo("RESUME_SCREENING");
        assertThat(aiRequest.featureName()).isEqualTo("resume-screening");
        assertThat(aiRequest.requesterEmployeeId()).isEqualTo(7L);
        assertThat(aiRequest.requesterRole()).isEqualTo("RECRUITER");
        assertThat(aiRequest.allowedRoles()).isEqualTo(Set.of("RECRUITER"));
        assertThat(aiRequest.prompt()).contains("Senior Java Developer", "Java, Spring Boot, PostgreSQL", "[NAME]", "[EMAIL]", "[PHONE]");
        assertThat(aiRequest.prompt()).doesNotContain("Nguyen Van A", "candidate@example.com", "0901234567");
    }
}
