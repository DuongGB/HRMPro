package com.hrmpro.module.performance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.attendance.entity.AttendanceLog;
import com.hrmpro.module.attendance.repository.AttendanceLogRepository;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.leave.entity.LeaveRequest;
import com.hrmpro.module.leave.repository.LeaveRequestRepository;
import com.hrmpro.module.organization.entity.Department;
import com.hrmpro.module.performance.dto.GeneratedReviewDraftDto;
import com.hrmpro.module.performance.dto.KpiRecordDto;
import com.hrmpro.module.performance.entity.KpiRecord;
import com.hrmpro.module.performance.entity.PerformanceReview;
import com.hrmpro.module.performance.entity.ReviewCycle;
import com.hrmpro.module.performance.repository.KpiRecordRepository;
import com.hrmpro.module.performance.repository.PerformanceReviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PerformanceAiService Unit Tests")
class PerformanceAiServiceTest {

    @Mock private PerformanceReviewRepository performanceReviewRepository;
    @Mock private KpiRecordRepository kpiRecordRepository;
    @Mock private AttendanceLogRepository attendanceLogRepository;
    @Mock private LeaveRequestRepository leaveRequestRepository;
    @Mock private AiPromptService aiPromptService;
    @Mock private AiDataMaskingService maskingService;

    private PerformanceAiService performanceAiService;

    @BeforeEach
    void setUp() {
        performanceAiService = new PerformanceAiService(
                performanceReviewRepository,
                kpiRecordRepository,
                attendanceLogRepository,
                leaveRequestRepository,
                aiPromptService,
                maskingService,
                new ObjectMapper()
        );
    }

    @Test
    @DisplayName("generateReviewDraft — gom KPI, self-evaluation, attendance, leave, trend và loại PII")
    void generateReviewDraft_UsesSafeStructuredContext() {
        PerformanceReview review = reviewFixture();
        when(performanceReviewRepository.findById(100L)).thenReturn(Optional.of(review));
        when(kpiRecordRepository.findByReviewId(100L)).thenReturn(List.of(kpiFixture(review)));
        when(attendanceLogRepository.findByEmployeeIdAndWorkDateBetween(10L, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30)))
                .thenReturn(List.of(
                        AttendanceLog.builder().status("LATE").build(),
                        AttendanceLog.builder().status("ABSENT").build(),
                        AttendanceLog.builder().status("ON_TIME").build()
                ));
        when(leaveRequestRepository.findByEmployeeId(10L)).thenReturn(List.of(
                LeaveRequest.builder()
                        .startDate(LocalDate.of(2026, 3, 1))
                        .endDate(LocalDate.of(2026, 3, 2))
                        .status("APPROVED")
                        .totalDays(BigDecimal.valueOf(2))
                        .build()
        ));
        when(performanceReviewRepository.findByEmployeeId(10L)).thenReturn(List.of(
                PerformanceReview.builder().id(99L).finalScore(BigDecimal.valueOf(3.5)).rating("GOOD").status("COMPLETED").build(),
                review
        ));
        when(maskingService.maskSensitiveText(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(aiPromptService.generate(any(AiGenerationRequest.class))).thenReturn(AiGenerationResult.builder()
                .content("""
                        {
                          "reviewerCommentDraft": "Nhan vien hoan thanh tot KPI backend va can cai thien planning.",
                          "goalsNextDraft": "Tap trung nang cao chat luong release va mentoring.",
                          "riskNotes": "Can theo doi so ngay di tre va vang mat."
                        }
                        """)
                .finishReason("STOP")
                .provider("mock")
                .model("mock-model")
                .build());

        GeneratedReviewDraftDto result = performanceAiService.generateReviewDraft(100L, 20L, "MANAGER");

        assertThat(result.getReviewerCommentDraft()).contains("hoan thanh tot KPI");
        assertThat(result.getGoalsNextDraft()).contains("mentoring");
        assertThat(result.getRiskNotes()).contains("di tre");

        ArgumentCaptor<AiGenerationRequest> captor = ArgumentCaptor.forClass(AiGenerationRequest.class);
        verify(aiPromptService).generate(captor.capture());
        AiGenerationRequest request = captor.getValue();
        assertThat(request.type()).isEqualTo("PERFORMANCE_REVIEW");
        assertThat(request.featureName()).isEqualTo("performance-review");
        assertThat(request.requesterEmployeeId()).isEqualTo(20L);
        assertThat(request.requesterRole()).isEqualTo("MANAGER");
        assertThat(request.prompt()).contains("Backend delivery", "Completed 9/10 release goals");
        assertThat(request.prompt()).contains("lateCount=1", "absenceCount=1", "approvedLeaveDays=2");
        assertThat(request.prompt()).contains("previousScores=[3.5]");
        assertThat(request.prompt()).doesNotContain(
                "employee@mail.com",
                "0901234567",
                "MALE",
                "1990-01-01",
                "123 Main Street",
                "50000000"
        );
    }

    @Test
    @DisplayName("generateReviewDraft — provider lỗi thì trả lỗi có kiểm soát")
    void generateReviewDraft_ProviderFailure_ThrowsControlledError() {
        PerformanceReview review = reviewFixture();
        when(performanceReviewRepository.findById(100L)).thenReturn(Optional.of(review));
        when(kpiRecordRepository.findByReviewId(100L)).thenReturn(List.of());
        when(attendanceLogRepository.findByEmployeeIdAndWorkDateBetween(any(), any(), any())).thenReturn(List.of());
        when(leaveRequestRepository.findByEmployeeId(10L)).thenReturn(List.of());
        when(performanceReviewRepository.findByEmployeeId(10L)).thenReturn(List.of(review));
        when(maskingService.maskSensitiveText(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(aiPromptService.generate(any(AiGenerationRequest.class)))
                .thenThrow(new AppException("AI provider timeout", HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> performanceAiService.generateReviewDraft(100L, 20L, "MANAGER"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("AI provider timeout");
    }

    private PerformanceReview reviewFixture() {
        Department department = Department.builder().id(2L).name("Engineering").build();
        Employee employee = Employee.builder()
                .id(10L)
                .employeeCode("EMP-010")
                .firstName("An")
                .lastName("Nguyen")
                .email("employee@mail.com")
                .phone("0901234567")
                .gender("MALE")
                .dateOfBirth(LocalDate.of(1990, 1, 1))
                .currentAddress("123 Main Street")
                .department(department)
                .build();
        Employee reviewer = Employee.builder().id(20L).firstName("Manager").lastName("Tran").build();
        ReviewCycle cycle = ReviewCycle.builder()
                .id(1L)
                .name("H1 2026")
                .startDate(LocalDate.of(2026, 1, 1))
                .endDate(LocalDate.of(2026, 6, 30))
                .build();
        return PerformanceReview.builder()
                .id(100L)
                .cycle(cycle)
                .employee(employee)
                .reviewer(reviewer)
                .selfScore(BigDecimal.valueOf(4))
                .strengths("Strong backend ownership")
                .improvements("Planning needs more detail")
                .goalsNext("Improve release reliability")
                .status("MANAGER_EVALUATING")
                .build();
    }

    private KpiRecord kpiFixture(PerformanceReview review) {
        return KpiRecord.builder()
                .id(501L)
                .review(review)
                .kpiName("Backend delivery")
                .weight(BigDecimal.valueOf(70))
                .target("Ship payroll and recruitment milestones")
                .actual("Completed 9/10 release goals")
                .score(BigDecimal.valueOf(4.2))
                .build();
    }
}
