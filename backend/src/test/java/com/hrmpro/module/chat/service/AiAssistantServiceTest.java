package com.hrmpro.module.chat.service;

import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.attendance.entity.AttendanceLog;
import com.hrmpro.module.attendance.repository.AttendanceLogRepository;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.leave.entity.LeaveBalance;
import com.hrmpro.module.leave.entity.LeaveType;
import com.hrmpro.module.leave.repository.LeaveBalanceRepository;
import com.hrmpro.module.knowledge.dto.KnowledgeCitationDto;
import com.hrmpro.module.knowledge.service.KnowledgeRetrievalService;
import com.hrmpro.module.payroll.entity.PayrollRun;
import com.hrmpro.module.payroll.entity.Payslip;
import com.hrmpro.module.payroll.repository.PayslipRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AiAssistantService Unit Tests")
class AiAssistantServiceTest {

    @Mock private EmployeeRepository employeeRepository;
    @Mock private LeaveBalanceRepository leaveBalanceRepository;
    @Mock private PayslipRepository payslipRepository;
    @Mock private AttendanceLogRepository attendanceLogRepository;
    @Mock private AiPromptService aiPromptService;
    @Mock private AiDataMaskingService maskingService;
    @Mock private KnowledgeRetrievalService knowledgeRetrievalService;

    private AiAssistantService aiAssistantService;

    @BeforeEach
    void setUp() {
        aiAssistantService = new AiAssistantService(
                employeeRepository,
                leaveBalanceRepository,
                payslipRepository,
                attendanceLogRepository,
                aiPromptService,
                maskingService,
                knowledgeRetrievalService
        );
    }

    @Test
    @DisplayName("answerSelfServiceQuestion — chỉ dùng dữ liệu self-service đã duyệt và mask prompt")
    void answerSelfServiceQuestion_UsesApprovedSelfServiceContext() {
        Employee employee = Employee.builder()
                .id(10L)
                .employeeCode("EMP-010")
                .firstName("An")
                .lastName("Nguyen")
                .email("an.nguyen@mail.com")
                .phone("0901234567")
                .hireDate(LocalDate.of(2024, 1, 15))
                .status("ACTIVE")
                .build();
        LeaveBalance balance = LeaveBalance.builder()
                .year(LocalDate.now().getYear())
                .leaveType(LeaveType.builder().name("Phép năm").build())
                .totalDays(BigDecimal.valueOf(12))
                .usedDays(BigDecimal.valueOf(3))
                .remainingDays(BigDecimal.valueOf(9))
                .build();
        PayrollRun run = PayrollRun.builder().year(2026).month(6).status("PUBLISHED").build();
        Payslip payslip = Payslip.builder()
                .payrollRun(run)
                .grossSalary(BigDecimal.valueOf(45000000))
                .netSalary(BigDecimal.valueOf(35500000))
                .build();

        when(employeeRepository.findById(10L)).thenReturn(Optional.of(employee));
        when(leaveBalanceRepository.findByEmployeeIdAndYear(10L, LocalDate.now().getYear())).thenReturn(List.of(balance));
        when(payslipRepository.findPublishedPayslipsByEmployeeId(10L)).thenReturn(List.of(payslip));
        when(attendanceLogRepository.findByEmployeeIdAndWorkDateBetween(any(), any(), any()))
                .thenReturn(List.of(AttendanceLog.builder().status("LATE").build()));
        when(maskingService.maskSensitiveText(anyString())).thenReturn("masked self-service context");
        when(aiPromptService.generate(any(AiGenerationRequest.class))).thenReturn(AiGenerationResult.builder()
                .content("Bạn còn 9 ngày phép năm và phiếu lương gần nhất là tháng 6/2026.")
                .finishReason("STOP")
                .provider("mock")
                .model("mock-model")
                .build());

        String answer = aiAssistantService.answerSelfServiceQuestion(10L, "Tôi còn bao nhiêu ngày phép?");

        assertThat(answer).contains("9 ngày phép");
        ArgumentCaptor<AiGenerationRequest> captor = ArgumentCaptor.forClass(AiGenerationRequest.class);
        verify(aiPromptService).generate(captor.capture());
        AiGenerationRequest request = captor.getValue();
        assertThat(request.type()).isEqualTo("CHATBOT");
        assertThat(request.featureName()).isEqualTo("chatbot");
        assertThat(request.requesterEmployeeId()).isEqualTo(10L);
        assertThat(request.requesterRole()).isEqualTo("EMPLOYEE");
        assertThat(request.prompt()).contains("masked self-service context");
    }

    @Test
    @DisplayName("answerSelfServiceQuestion — câu hỏi chính sách phải có citation từ knowledge base")
    void answerSelfServiceQuestion_UsesKnowledgeCitationsForPolicyQuestions() {
        Employee employee = Employee.builder()
                .id(10L)
                .employeeCode("EMP-010")
                .firstName("An")
                .lastName("Nguyen")
                .status("ACTIVE")
                .build();
        KnowledgeCitationDto citation = new KnowledgeCitationDto(
                99L,
                "HR Handbook 2026",
                "POLICY",
                4,
                "Nghi phep nam",
                "Nhan vien toan thoi gian co 12 ngay nghi phep nam.",
                3
        );

        when(employeeRepository.findById(10L)).thenReturn(Optional.of(employee));
        when(leaveBalanceRepository.findByEmployeeIdAndYear(10L, LocalDate.now().getYear())).thenReturn(List.of());
        when(payslipRepository.findPublishedPayslipsByEmployeeId(10L)).thenReturn(List.of());
        when(attendanceLogRepository.findByEmployeeIdAndWorkDateBetween(any(), any(), any())).thenReturn(List.of());
        when(knowledgeRetrievalService.retrieveTopCitations("Chính sách nghỉ phép năm thế nào?", 3))
                .thenReturn(List.of(citation));
        when(maskingService.maskSensitiveText(anyString())).thenAnswer(invocation -> invocation.getArgument(0, String.class));
        when(aiPromptService.generate(any(AiGenerationRequest.class))).thenReturn(AiGenerationResult.builder()
                .content("Theo HR Handbook 2026 trang 4, nhân viên có 12 ngày nghỉ phép năm.")
                .finishReason("STOP")
                .provider("mock")
                .model("mock-model")
                .build());

        String answer = aiAssistantService.answerSelfServiceQuestion(10L, "Chính sách nghỉ phép năm thế nào?");

        assertThat(answer).contains("HR Handbook 2026");
        ArgumentCaptor<AiGenerationRequest> captor = ArgumentCaptor.forClass(AiGenerationRequest.class);
        verify(aiPromptService).generate(captor.capture());
        assertThat(captor.getValue().prompt())
                .contains("Policy citations")
                .contains("HR Handbook 2026")
                .contains("page=4")
                .contains("Nhan vien toan thoi gian");
    }

    @Test
    @DisplayName("answerSelfServiceQuestion — câu hỏi chính sách không có citation thì từ chối trả lời")
    void answerSelfServiceQuestion_NoPolicyCitation_ReturnsInsufficientContext() {
        Employee employee = Employee.builder()
                .id(10L)
                .employeeCode("EMP-010")
                .firstName("An")
                .lastName("Nguyen")
                .status("ACTIVE")
                .build();

        when(employeeRepository.findById(10L)).thenReturn(Optional.of(employee));
        when(knowledgeRetrievalService.retrieveTopCitations("Chính sách remote work thế nào?", 3))
                .thenReturn(List.of());

        String answer = aiAssistantService.answerSelfServiceQuestion(10L, "Chính sách remote work thế nào?");

        assertThat(answer).contains("chưa có đủ dữ liệu chính sách");
    }
}
