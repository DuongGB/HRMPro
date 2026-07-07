package com.hrmpro.module.chat.service;

import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.attendance.entity.AttendanceLog;
import com.hrmpro.module.attendance.repository.AttendanceLogRepository;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.knowledge.dto.KnowledgeCitationDto;
import com.hrmpro.module.knowledge.service.KnowledgeRetrievalService;
import com.hrmpro.module.leave.entity.LeaveBalance;
import com.hrmpro.module.leave.repository.LeaveBalanceRepository;
import com.hrmpro.module.payroll.entity.Payslip;
import com.hrmpro.module.payroll.repository.PayslipRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AiAssistantService {

    public static final Long AI_BOT_ID = 0L;
    public static final String AI_BOT_NAME = "HRMPro AI Assistant";

    private static final Set<String> ALLOWED_ROLES = Set.of("EMPLOYEE", "MANAGER", "HR_ADMIN", "HR_STAFF", "SUPER_ADMIN");

    private final EmployeeRepository employeeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final PayslipRepository payslipRepository;
    private final AttendanceLogRepository attendanceLogRepository;
    private final AiPromptService aiPromptService;
    private final AiDataMaskingService maskingService;
    private final KnowledgeRetrievalService knowledgeRetrievalService;

    public String answerSelfServiceQuestion(Long employeeId, String question) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân viên ID: " + employeeId, HttpStatus.NOT_FOUND));

        List<KnowledgeCitationDto> citations = isPolicyQuestion(question)
                ? knowledgeRetrievalService.retrieveTopCitations(question, 3)
                : List.of();
        if (isPolicyQuestion(question) && citations.isEmpty()) {
            return "Mình chưa có đủ dữ liệu chính sách để trả lời câu hỏi này.";
        }

        String maskedContext = maskingService.maskSensitiveText(buildSelfServiceContext(employee, question, citations));
        AiGenerationRequest request = AiGenerationRequest.builder()
                .type("CHATBOT")
                .featureName("chatbot")
                .prompt(buildPrompt(maskedContext))
                .requesterEmployeeId(employeeId)
                .requesterRole("EMPLOYEE")
                .allowedRoles(ALLOWED_ROLES)
                .build();

        AiGenerationResult result = aiPromptService.generate(request);
        if (result.content() == null || result.content().isBlank()) {
            return "Mình chưa có đủ dữ liệu để trả lời câu hỏi này.";
        }
        return result.content().trim();
    }

    private String buildSelfServiceContext(Employee employee, String question, List<KnowledgeCitationDto> citations) {
        int year = LocalDate.now().getYear();
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate today = LocalDate.now();

        List<LeaveBalance> balances = leaveBalanceRepository.findByEmployeeIdAndYear(employee.getId(), year);
        List<Payslip> payslips = payslipRepository.findPublishedPayslipsByEmployeeId(employee.getId());
        List<AttendanceLog> attendanceLogs = attendanceLogRepository.findByEmployeeIdAndWorkDateBetween(employee.getId(), monthStart, today);

        long lateCount = attendanceLogs.stream().filter(log -> "LATE".equals(log.getStatus())).count();
        String leaveSummary = balances.stream()
                .map(balance -> String.format("%s: total=%s, used=%s, remaining=%s",
                        balance.getLeaveType() != null ? safe(balance.getLeaveType().getName()) : "Leave",
                        number(balance.getTotalDays()),
                        number(balance.getUsedDays()),
                        number(balance.getRemainingDays())))
                .collect(Collectors.joining("; "));
        Payslip latestPayslip = payslips.isEmpty() ? null : payslips.get(0);

        return String.format("""
                User question: %s
                Employee profile: code=%s, status=%s, department=%s, position=%s, hireDate=%s
                Leave balance year %d: %s
                Latest published payslip: %s
                Current month late count: %d
                Policy citations:
                %s
                """,
                safe(question),
                safe(employee.getEmployeeCode()),
                safe(employee.getStatus()),
                employee.getDepartment() != null ? safe(employee.getDepartment().getName()) : "",
                employee.getPosition() != null ? safe(employee.getPosition().getName()) : "",
                employee.getHireDate() != null ? employee.getHireDate() : "",
                year,
                leaveSummary.isBlank() ? "No leave balance found" : leaveSummary,
                formatPayslip(latestPayslip),
                lateCount,
                formatCitations(citations));
    }

    private String buildPrompt(String maskedContext) {
        return "Ban la tro ly HR noi bo cua HRMPro. Chi tra loi cac cau hoi tu phuc vu dua tren du lieu duoc cung cap: "
                + "so du phep, phieu luong gan nhat, so lan di tre trong thang, va tom tat ho so nhan vien cua chinh nguoi hoi. "
                + "Neu tra loi cau hoi chinh sach, bat buoc dua tren Policy citations va neu khong co citation thi noi khong du ngu canh. "
                + "Khong thuc hien hanh dong ghi du lieu.\n\n"
                + maskedContext;
    }

    private String formatCitations(List<KnowledgeCitationDto> citations) {
        if (citations == null || citations.isEmpty()) {
            return "No policy citations found";
        }
        return citations.stream()
                .map(citation -> String.format("- title=%s, category=%s, page=%s, section=%s, content=%s",
                        safe(citation.documentTitle()),
                        safe(citation.category()),
                        citation.pageNumber() == null ? "" : citation.pageNumber(),
                        safe(citation.sectionTitle()),
                        safe(citation.content())))
                .collect(Collectors.joining("\n"));
    }

    private boolean isPolicyQuestion(String question) {
        String normalized = safe(question).toLowerCase();
        return normalized.contains("chính sách")
                || normalized.contains("chinh sach")
                || normalized.contains("quy định")
                || normalized.contains("quy dinh")
                || normalized.contains("policy")
                || normalized.contains("handbook");
    }

    private String formatPayslip(Payslip payslip) {
        if (payslip == null || payslip.getPayrollRun() == null) {
            return "No published payslip found";
        }
        return String.format("%s/%s, gross=%s, net=%s",
                payslip.getPayrollRun().getMonth(),
                payslip.getPayrollRun().getYear(),
                number(payslip.getGrossSalary()),
                number(payslip.getNetSalary()));
    }

    private String number(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
