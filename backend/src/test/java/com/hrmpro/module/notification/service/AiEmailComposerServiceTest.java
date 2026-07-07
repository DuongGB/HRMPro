package com.hrmpro.module.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.organization.entity.Department;
import com.hrmpro.module.payroll.entity.PayrollRun;
import com.hrmpro.module.payroll.entity.Payslip;
import com.hrmpro.module.recruitment.entity.Application;
import com.hrmpro.module.recruitment.entity.Interview;
import com.hrmpro.module.recruitment.entity.JobPosting;
import com.hrmpro.module.recruitment.enums.InterviewType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AiEmailComposerService Unit Tests")
class AiEmailComposerServiceTest {

    @Mock private AiPromptService aiPromptService;
    @Mock private AiDataMaskingService maskingService;

    private AiEmailComposerService composerService;

    @BeforeEach
    void setUp() {
        composerService = new AiEmailComposerService(aiPromptService, maskingService, new ObjectMapper());
    }

    @Test
    @DisplayName("composeInterviewInvitationForCandidate — dùng prompt đã mask candidate contact")
    void composeInterviewInvitationForCandidate_MasksCandidateContactBeforeProviderCall() {
        Interview interview = interviewFixture();
        AiEmailComposerService.EmailDraft fallback = new AiEmailComposerService.EmailDraft("Fallback subject", "Fallback body");

        when(maskingService.maskSensitiveText(contains("john.doe@mail.com")))
                .thenReturn("Candidate: [NAME]\nEmail: [EMAIL]\nPhone: [PHONE]\nJob: Senior Java Developer");
        when(aiPromptService.generate(any(AiGenerationRequest.class))).thenReturn(AiGenerationResult.builder()
                .content("""
                        {
                          "subject": "[HRMPro] Thu moi phong van Senior Java Developer",
                          "body": "Xin chao, moi ban tham gia phong van theo lich de xuat."
                        }
                        """)
                .finishReason("STOP")
                .provider("mock")
                .model("mock-model")
                .build());

        AiEmailComposerService.EmailDraft result = composerService.composeInterviewInvitationForCandidate(interview, fallback);

        assertThat(result.subject()).contains("Thu moi phong van");
        assertThat(result.body()).contains("moi ban tham gia");

        ArgumentCaptor<AiGenerationRequest> captor = ArgumentCaptor.forClass(AiGenerationRequest.class);
        verify(aiPromptService).generate(captor.capture());
        AiGenerationRequest request = captor.getValue();
        assertThat(request.type()).isEqualTo("SMART_EMAIL");
        assertThat(request.featureName()).isEqualTo("smart-email");
        assertThat(request.requesterEmployeeId()).isEqualTo(3L);
        assertThat(request.requesterRole()).isEqualTo("RECRUITER");
        assertThat(request.prompt()).contains("[EMAIL]", "[PHONE]");
        assertThat(request.prompt()).doesNotContain("john.doe@mail.com", "0901234567");
    }

    @Test
    @DisplayName("composeInterviewApprovalRequest — provider lỗi thì trả fallback deterministic")
    void composeInterviewApprovalRequest_ProviderFailure_ReturnsFallback() {
        Interview interview = interviewFixture();
        Employee manager = Employee.builder()
                .id(8L)
                .firstName("Lan")
                .lastName("Tran")
                .email("manager@mail.com")
                .build();
        AiEmailComposerService.EmailDraft fallback = new AiEmailComposerService.EmailDraft("Fallback approval", "Fallback approval body");

        when(maskingService.maskSensitiveText(any(String.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(aiPromptService.generate(any(AiGenerationRequest.class)))
                .thenThrow(new AppException("AI feature is disabled: smart-email", HttpStatus.FORBIDDEN));

        AiEmailComposerService.EmailDraft result = composerService.composeInterviewApprovalRequest(interview, manager, fallback);

        assertThat(result).isEqualTo(fallback);
    }

    @Test
    @DisplayName("composePayslipReadySummary — mask payroll amounts before provider call")
    void composePayslipReadySummary_MasksPayrollAmountsBeforeProviderCall() {
        Payslip payslip = payslipFixture();
        AiEmailComposerService.EmailDraft fallback = new AiEmailComposerService.EmailDraft("Payslip ready", "Payslip ready body");

        when(maskingService.maskSensitiveText(contains("45000000.00")))
                .thenReturn("Employee: [NAME]\nGross salary: [MONEY]\nNet salary: [MONEY]\nPeriod: 6/2026");
        when(aiPromptService.generate(any(AiGenerationRequest.class))).thenReturn(AiGenerationResult.builder()
                .content("""
                        {
                          "subject": "[HRMPro] Bang luong thang 06/2026 da san sang",
                          "body": "Bang luong cua ban da duoc phat hanh tren HRMPro."
                        }
                        """)
                .finishReason("STOP")
                .provider("mock")
                .model("mock-model")
                .build());

        AiEmailComposerService.EmailDraft result = composerService.composePayslipReadySummary(payslip, fallback);

        assertThat(result.subject()).contains("06/2026");
        ArgumentCaptor<AiGenerationRequest> captor = ArgumentCaptor.forClass(AiGenerationRequest.class);
        verify(aiPromptService).generate(captor.capture());
        assertThat(captor.getValue().requesterRole()).isEqualTo("HR_ADMIN");
        assertThat(captor.getValue().prompt()).contains("[MONEY]");
        assertThat(captor.getValue().prompt()).doesNotContain("45000000.00", "35500000.00");
    }

    private Interview interviewFixture() {
        Employee recruiter = Employee.builder()
                .id(3L)
                .firstName("Recruiter")
                .lastName("Tran")
                .email("recruiter@mail.com")
                .build();
        Department department = Department.builder()
                .id(4L)
                .name("Engineering")
                .managerId(8L)
                .build();
        JobPosting job = JobPosting.builder()
                .id(10L)
                .title("Senior Java Developer")
                .department(department)
                .createdBy(recruiter)
                .build();
        Application application = Application.builder()
                .id(20L)
                .candidateName("John Doe")
                .candidateEmail("john.doe@mail.com")
                .candidatePhone("0901234567")
                .jobPosting(job)
                .build();
        return Interview.builder()
                .id(30L)
                .application(application)
                .round(2)
                .scheduledAt(LocalDateTime.of(2026, 7, 15, 9, 30))
                .interviewType(InterviewType.ONLINE)
                .meetingUrl("https://meet.example.com/hrmpro")
                .build();
    }

    private Payslip payslipFixture() {
        Employee employee = Employee.builder()
                .id(11L)
                .firstName("An")
                .lastName("Nguyen")
                .email("an.nguyen@mail.com")
                .build();
        Employee runBy = Employee.builder()
                .id(2L)
                .firstName("HR")
                .lastName("Admin")
                .email("hr.admin@mail.com")
                .build();
        PayrollRun run = PayrollRun.builder()
                .id(6L)
                .year(2026)
                .month(6)
                .status("PUBLISHED")
                .runBy(runBy)
                .build();
        return Payslip.builder()
                .id(100L)
                .employee(employee)
                .payrollRun(run)
                .grossSalary(new BigDecimal("45000000.00"))
                .netSalary(new BigDecimal("35500000.00"))
                .pdfUrl("payslips/2026-06-11.pdf")
                .build();
    }
}
