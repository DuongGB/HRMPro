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
                        balance.getLeaveType() != null ? safe(balance.getLeaveType().getName()) : "Nghỉ phép",
                        number(balance.getTotalDays()),
                        number(balance.getUsedDays()),
                        number(balance.getRemainingDays())))
                .collect(Collectors.joining("; "));
        Payslip latestPayslip = payslips.isEmpty() ? null : payslips.get(0);

        return String.format("""
                Câu hỏi người dùng: %s
                Hồ sơ nhân viên: mã=%s, trạng thái=%s, phòng ban=%s, chức vụ=%s, ngày vào làm=%s
                Số dư phép năm %d: %s
                Phiếu lương đã công bố gần nhất: %s
                Số lần đi muộn trong tháng hiện tại: %d
                Trích dẫn chính sách:
                %s
                """,
                safe(question),
                safe(employee.getEmployeeCode()),
                safe(employee.getStatus()),
                employee.getDepartment() != null ? safe(employee.getDepartment().getName()) : "",
                employee.getPosition() != null ? safe(employee.getPosition().getName()) : "",
                employee.getHireDate() != null ? employee.getHireDate() : "",
                year,
                leaveSummary.isBlank() ? "Không tìm thấy số dư phép" : leaveSummary,
                formatPayslip(latestPayslip),
                lateCount,
                formatCitations(citations));
    }

    private String buildPrompt(String maskedContext) {
        return "Bạn là trợ lý HR nội bộ của HRMPro. Chỉ trả lời các câu hỏi tự phục vụ dựa trên dữ liệu được cung cấp: "
                + "số dư phép, phiếu lương gần nhất, số lần đi trễ trong tháng và tóm tắt hồ sơ nhân viên của chính người hỏi. "
                + "Nếu trả lời câu hỏi chính sách, bắt buộc dựa trên trích dẫn chính sách và nếu không có trích dẫn thì nói không đủ ngữ cảnh. "
                + "Không thực hiện hành động ghi dữ liệu.\n\n"
                + maskedContext;
    }

    private String formatCitations(List<KnowledgeCitationDto> citations) {
        if (citations == null || citations.isEmpty()) {
            return "Không tìm thấy trích dẫn chính sách";
        }
        return citations.stream()
                .map(citation -> String.format("- tiêu đề=%s, danh mục=%s, trang=%s, mục=%s, nội dung=%s",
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
            return "Không tìm thấy phiếu lương đã công bố";
        }
        return String.format("%s/%s, lương gộp=%s, lương thực nhận=%s",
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
