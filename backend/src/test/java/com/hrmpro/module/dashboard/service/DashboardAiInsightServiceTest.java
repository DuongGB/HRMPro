package com.hrmpro.module.dashboard.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.dashboard.dto.AiInsightDto;
import com.hrmpro.module.dashboard.dto.DashboardReportDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("DashboardAiInsightService Unit Tests")
class DashboardAiInsightServiceTest {

    @Test
    @DisplayName("generateInsights uses dashboard report context, masks prompt, and caches per employee role")
    void generateInsights_UsesDashboardContextAndCaches() {
        ReportService reportService = mock(ReportService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        AtomicReference<AiGenerationRequest> providerRequest = new AtomicReference<>();
        AiPromptService promptService = promptServiceCapturing(providerRequest);
        DashboardAiInsightService service = new DashboardAiInsightService(
                reportService,
                promptService,
                new AiDataMaskingService(),
                redisTemplate,
                Duration.ofHours(1),
                new ObjectMapper()
        );
        List<String> roles = List.of("ROLE_HR_ADMIN");
        DashboardReportDto report = DashboardReportDto.builder()
                .totalEmployees(42L)
                .activeJobs(3L)
                .totalApplications(18L)
                .currentMonthPayrollCost(BigDecimal.valueOf(123_000_000L))
                .turnoverRate(4.2)
                .deptHeadcounts(List.of(new DashboardReportDto.DeptHeadcount("Engineering", 12L)))
                .recruitmentFunnels(List.of(new DashboardReportDto.RecruitmentFunnel("NEW", "Moi", 5L)))
                .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("ai:dashboard-insights:10:ROLE_HR_ADMIN")).thenReturn(null);
        when(reportService.getDashboardReport(10L, roles)).thenReturn(report);

        AiInsightDto insight = service.generateInsights(10L, roles);

        assertThat(insight.getSummary()).isEqualTo("Tóm tắt dashboard từ MockAiProvider.");
        assertThat(insight.getRecommendations()).contains("Theo dõi biến động tuyển dụng");
        assertThat(insight.getGeneratedBy()).isEqualTo("mock");
        assertThat(providerRequest.get().type()).isEqualTo("DASHBOARD_INSIGHTS");
        assertThat(providerRequest.get().featureName()).isEqualTo("dashboard-insights");
        assertThat(providerRequest.get().requesterRole()).isEqualTo("HR_ADMIN");
        assertThat(providerRequest.get().allowedRoles()).isEqualTo(Set.of("HR_ADMIN", "HR_STAFF", "MANAGER", "RECRUITER", "SUPER_ADMIN"));
        assertThat(providerRequest.get().prompt())
                .contains("totalEmployees=42", "activeJobs=3", "turnoverRate=4.2")
                .doesNotContain("123000000");
        verify(valueOperations).set(eq("ai:dashboard-insights:10:ROLE_HR_ADMIN"), any(AiInsightDto.class), eq(Duration.ofHours(1)));
    }

    @Test
    @DisplayName("generateInsights returns cached insight without provider call")
    void generateInsights_ReturnsCachedInsight() {
        ReportService reportService = mock(ReportService.class);
        AiPromptService promptService = mock(AiPromptService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        AiInsightDto cached = AiInsightDto.builder()
                .summary("Cached summary")
                .recommendations(List.of("Cached recommendation"))
                .generatedBy("cache")
                .build();
        DashboardAiInsightService service = new DashboardAiInsightService(
                reportService,
                promptService,
                new AiDataMaskingService(),
                redisTemplate,
                Duration.ofHours(1),
                new ObjectMapper()
        );

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("ai:dashboard-insights:10:ROLE_MANAGER")).thenReturn(cached);

        AiInsightDto insight = service.generateInsights(10L, List.of("ROLE_MANAGER"));

        assertThat(insight).isSameAs(cached);
        verify(promptService, never()).generate(any(AiGenerationRequest.class));
        verify(reportService, never()).getDashboardReport(any(), any());
    }

    @Test
    @DisplayName("generateInsights falls back to deterministic insight when AI is unavailable")
    void generateInsights_WhenAiUnavailable_ReturnsDeterministicInsight() {
        ReportService reportService = mock(ReportService.class);
        AiPromptService promptService = mock(AiPromptService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        DashboardAiInsightService service = new DashboardAiInsightService(
                reportService,
                promptService,
                new AiDataMaskingService(),
                redisTemplate,
                Duration.ofHours(1),
                new ObjectMapper()
        );
        List<String> roles = List.of("ROLE_HR_ADMIN");
        DashboardReportDto report = DashboardReportDto.builder()
                .totalEmployees(42L)
                .activeJobs(3L)
                .totalApplications(18L)
                .currentMonthPayrollCost(BigDecimal.valueOf(123_000_000L))
                .turnoverRate(4.2)
                .deptHeadcounts(List.of(new DashboardReportDto.DeptHeadcount("Engineering", 12L)))
                .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("ai:dashboard-insights:10:ROLE_HR_ADMIN")).thenReturn(null);
        when(reportService.getDashboardReport(10L, roles)).thenReturn(report);
        when(promptService.generate(any(AiGenerationRequest.class)))
                .thenThrow(new AppException("AI đang tắt", HttpStatus.SERVICE_UNAVAILABLE));

        AiInsightDto insight = service.generateInsights(10L, roles);

        assertThat(insight.getGeneratedBy()).isEqualTo("deterministic");
        assertThat(insight.getSummary()).contains("42 nhân viên");
        assertThat(insight.getRecommendations()).isNotEmpty();
        verify(valueOperations).set(eq("ai:dashboard-insights:10:ROLE_HR_ADMIN"), any(AiInsightDto.class), eq(Duration.ofHours(1)));
    }

    private AiPromptService promptServiceCapturing(AtomicReference<AiGenerationRequest> providerRequest) {
        return new AiPromptService(
                request -> {
                    providerRequest.set(request);
                    return AiGenerationResult.builder()
                            .content("""
                                    {
                                      "summary": "Tóm tắt dashboard từ MockAiProvider.",
                                      "recommendations": ["Theo dõi biến động tuyển dụng", "Kiểm tra dữ liệu chấm công"],
                                      "riskHighlights": ["Chi phí lương cần được theo dõi"],
                                      "generatedBy": "mock"
                                    }
                                    """)
                            .finishReason("STOP")
                            .inputTokens(20)
                            .outputTokens(12)
                            .provider("mock")
                            .model("mock-model")
                            .build();
                },
                new AiDataMaskingService(),
                mock(),
                mock()
        );
    }
}
