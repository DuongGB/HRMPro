package com.hrmpro.module.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.payroll.entity.Payslip;
import com.hrmpro.module.recruitment.entity.Application;
import com.hrmpro.module.recruitment.entity.Interview;
import com.hrmpro.module.recruitment.entity.JobPosting;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AiEmailComposerService {

    private static final String REQUEST_TYPE = "SMART_EMAIL";
    private static final String FEATURE_NAME = "smart-email";
    private static final Set<String> ALLOWED_ROLES = Set.of("RECRUITER", "HR_ADMIN", "HR_STAFF");
    private static final DateTimeFormatter INTERVIEW_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final AiPromptService aiPromptService;
    private final AiDataMaskingService maskingService;
    private final ObjectMapper objectMapper;

    public record EmailDraft(String subject, String body) {
    }

    public EmailDraft composeInterviewApprovalRequest(Interview interview, Employee manager, EmailDraft fallback) {
        Application app = interview.getApplication();
        JobPosting job = app.getJobPosting();
        String context = String.format(
                "Manager name: %s%nCandidate name: %s%nCandidate email: %s%nCandidate phone: %s%nJob title: %s%nDepartment: %s%nRound: %d%nScheduled time: %s%nInterview type: %s%nLocation or meeting URL: %s",
                fullName(manager),
                safe(app.getCandidateName()),
                safe(app.getCandidateEmail()),
                safe(app.getCandidatePhone()),
                safe(job.getTitle()),
                job.getDepartment() != null ? safe(job.getDepartment().getName()) : "",
                interview.getRound(),
                formatInterviewTime(interview),
                interview.getInterviewType(),
                meetingPlace(interview)
        );
        return generateDraft("INTERVIEW_APPROVAL_REQUEST", context, requesterEmployeeId(interview), "RECRUITER", fallback);
    }

    public EmailDraft composeInterviewInvitationForCandidate(Interview interview, EmailDraft fallback) {
        Application app = interview.getApplication();
        JobPosting job = app.getJobPosting();
        String context = String.format(
                "Candidate name: %s%nCandidate email: %s%nCandidate phone: %s%nJob title: %s%nRound: %d%nScheduled time: %s%nInterview type: %s%nLocation or meeting URL: %s",
                safe(app.getCandidateName()),
                safe(app.getCandidateEmail()),
                safe(app.getCandidatePhone()),
                safe(job.getTitle()),
                interview.getRound(),
                formatInterviewTime(interview),
                interview.getInterviewType(),
                meetingPlace(interview)
        );
        return generateDraft("INTERVIEW_INVITATION_CANDIDATE", context, requesterEmployeeId(interview), "RECRUITER", fallback);
    }

    public EmailDraft composeInterviewInvitationForInterviewer(Interview interview, Employee interviewer, EmailDraft fallback) {
        Application app = interview.getApplication();
        JobPosting job = app.getJobPosting();
        String context = String.format(
                "Interviewer name: %s%nCandidate name: %s%nCandidate email: %s%nCandidate phone: %s%nJob title: %s%nRound: %d%nScheduled time: %s%nInterview type: %s%nLocation or meeting URL: %s",
                fullName(interviewer),
                safe(app.getCandidateName()),
                safe(app.getCandidateEmail()),
                safe(app.getCandidatePhone()),
                safe(job.getTitle()),
                interview.getRound(),
                formatInterviewTime(interview),
                interview.getInterviewType(),
                meetingPlace(interview)
        );
        return generateDraft("INTERVIEW_INVITATION_INTERVIEWER", context, requesterEmployeeId(interview), "RECRUITER", fallback);
    }

    public EmailDraft composeInterviewApprovalSummaryForRecruiter(Interview interview, Employee recruiter, EmailDraft fallback) {
        Application app = interview.getApplication();
        JobPosting job = app.getJobPosting();
        String context = String.format(
                "Recruiter name: %s%nCandidate name: %s%nJob title: %s%nScheduled time: %s%nApproval status: %s%nApproval feedback: %s",
                fullName(recruiter),
                safe(app.getCandidateName()),
                safe(job.getTitle()),
                formatInterviewTime(interview),
                interview.getApprovalStatus(),
                safe(interview.getApprovalFeedback())
        );
        return generateDraft("INTERVIEW_APPROVAL_SUMMARY", context, employeeId(recruiter), "RECRUITER", fallback);
    }

    public EmailDraft composePayslipReadySummary(Payslip payslip, EmailDraft fallback) {
        Employee employee = payslip.getEmployee();
        String context = String.format(
                "Employee name: %s%nEmployee email: %s%nPayroll period: %s/%s%nGross salary: %s%nNet salary: %s%nPayslip PDF URL: %s",
                fullName(employee),
                safe(employee != null ? employee.getEmail() : null),
                payslip.getPayrollRun() != null ? payslip.getPayrollRun().getMonth() : "",
                payslip.getPayrollRun() != null ? payslip.getPayrollRun().getYear() : "",
                money(payslip.getGrossSalary()),
                money(payslip.getNetSalary()),
                safe(payslip.getPdfUrl())
        );
        Long requesterEmployeeId = payslip.getPayrollRun() != null && payslip.getPayrollRun().getRunBy() != null
                ? payslip.getPayrollRun().getRunBy().getId()
                : null;
        return generateDraft("PAYSLIP_READY_SUMMARY", context, requesterEmployeeId, "HR_ADMIN", fallback);
    }

    private EmailDraft generateDraft(String emailType, String rawContext, Long requesterEmployeeId, String requesterRole, EmailDraft fallback) {
        try {
            String maskedContext = maskingService.maskSensitiveText(rawContext);
            AiGenerationRequest request = AiGenerationRequest.builder()
                    .type(REQUEST_TYPE)
                    .featureName(FEATURE_NAME)
                    .prompt(buildPrompt(emailType, maskedContext))
                    .requesterEmployeeId(requesterEmployeeId)
                    .requesterRole(requesterRole)
                    .allowedRoles(ALLOWED_ROLES)
                    .metadata(Map.of("emailType", emailType))
                    .build();

            AiGenerationResult result = aiPromptService.generate(request);
            EmailDraft draft = objectMapper.readValue(extractJsonObject(result.content()), EmailDraft.class);
            if (isBlank(draft.subject()) || isBlank(draft.body())) {
                return fallback;
            }
            return draft;
        } catch (JsonProcessingException | RuntimeException ex) {
            return fallback;
        }
    }

    private String buildPrompt(String emailType, String maskedContext) {
        return "Bạn là trợ lý nhân sự của HRMPro. Hãy viết email tiếng Việt ngắn gọn, lịch sự, rõ hành động cần làm. "
                + "Chỉ trả về JSON hợp lệ với hai key subject và body.\n\n"
                + "Loại email: " + emailType + "\n"
                + "Ngữ cảnh đã ẩn dữ liệu nhạy cảm:\n" + maskedContext;
    }

    private String extractJsonObject(String content) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        int firstBrace = trimmed.indexOf('{');
        int lastBrace = trimmed.lastIndexOf('}');
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return trimmed.substring(firstBrace, lastBrace + 1);
        }
        return trimmed;
    }

    private Long requesterEmployeeId(Interview interview) {
        JobPosting job = interview.getApplication() != null ? interview.getApplication().getJobPosting() : null;
        return job != null && job.getCreatedBy() != null ? job.getCreatedBy().getId() : null;
    }

    private Long employeeId(Employee employee) {
        return employee == null ? null : employee.getId();
    }

    private String formatInterviewTime(Interview interview) {
        return interview.getScheduledAt() == null ? "" : interview.getScheduledAt().format(INTERVIEW_TIME_FORMATTER);
    }

    private String meetingPlace(Interview interview) {
        return !isBlank(interview.getLocation()) ? interview.getLocation() : safe(interview.getMeetingUrl());
    }

    private String fullName(Employee employee) {
        return employee == null ? "" : safe(employee.getFullName());
    }

    private String money(BigDecimal amount) {
        return amount == null ? "" : amount.toPlainString();
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
