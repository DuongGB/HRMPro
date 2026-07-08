package com.hrmpro.module.performance.service;

import com.fasterxml.jackson.core.JsonProcessingException;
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
import com.hrmpro.module.performance.dto.GeneratedReviewDraftDto;
import com.hrmpro.module.performance.entity.KpiRecord;
import com.hrmpro.module.performance.entity.PerformanceReview;
import com.hrmpro.module.performance.entity.ReviewCycle;
import com.hrmpro.module.performance.repository.KpiRecordRepository;
import com.hrmpro.module.performance.repository.PerformanceReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PerformanceAiService {

    private static final String REQUEST_TYPE = "PERFORMANCE_REVIEW";
    private static final String FEATURE_NAME = "performance-review";
    private static final Set<String> ALLOWED_ROLES = Set.of("MANAGER", "HR_ADMIN", "SUPER_ADMIN");

    private final PerformanceReviewRepository performanceReviewRepository;
    private final KpiRecordRepository kpiRecordRepository;
    private final AttendanceLogRepository attendanceLogRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final AiPromptService aiPromptService;
    private final AiDataMaskingService maskingService;
    private final ObjectMapper objectMapper;

    public GeneratedReviewDraftDto generateReviewDraft(Long reviewId, Long requesterEmployeeId, String requesterRole) {
        PerformanceReview review = performanceReviewRepository.findById(reviewId)
                .orElseThrow(() -> new AppException("Không tìm thấy phiếu đánh giá ID: " + reviewId, HttpStatus.NOT_FOUND));

        String safeContext = maskingService.maskSensitiveText(buildContext(review));
        AiGenerationRequest request = AiGenerationRequest.builder()
                .type(REQUEST_TYPE)
                .featureName(FEATURE_NAME)
                .prompt(buildPrompt(safeContext))
                .requesterEmployeeId(requesterEmployeeId)
                .requesterRole(requesterRole)
                .allowedRoles(ALLOWED_ROLES)
                .metadata(Map.of("reviewId", reviewId))
                .build();

        AiGenerationResult result = aiPromptService.generate(request);
        try {
            GeneratedReviewDraftDto draft = objectMapper.readValue(extractJsonObject(result.content()), GeneratedReviewDraftDto.class);
            if (isBlank(draft.getReviewerCommentDraft()) || isBlank(draft.getGoalsNextDraft())) {
                throw new AppException("Phản hồi bản nháp đánh giá từ AI chưa đầy đủ", HttpStatus.BAD_GATEWAY);
            }
            return draft;
        } catch (JsonProcessingException ex) {
            throw new AppException("Phản hồi bản nháp đánh giá từ AI không hợp lệ", HttpStatus.BAD_GATEWAY);
        }
    }

    private String buildContext(PerformanceReview review) {
        Employee employee = review.getEmployee();
        ReviewCycle cycle = review.getCycle();
        Long employeeId = employee != null ? employee.getId() : null;
        LocalDate startDate = cycle != null && cycle.getStartDate() != null ? cycle.getStartDate() : LocalDate.now().minusMonths(6);
        LocalDate endDate = cycle != null && cycle.getEndDate() != null ? cycle.getEndDate() : LocalDate.now();

        List<KpiRecord> kpis = kpiRecordRepository.findByReviewId(review.getId());
        List<AttendanceLog> attendanceLogs = employeeId == null
                ? List.of()
                : attendanceLogRepository.findByEmployeeIdAndWorkDateBetween(employeeId, startDate, endDate);
        List<LeaveRequest> leaveRequests = employeeId == null ? List.of() : leaveRequestRepository.findByEmployeeId(employeeId);
        List<PerformanceReview> previousReviews = employeeId == null ? List.of() : performanceReviewRepository.findByEmployeeId(employeeId);

        long lateCount = attendanceLogs.stream().filter(log -> "LATE".equals(log.getStatus())).count();
        long absenceCount = attendanceLogs.stream().filter(log -> "ABSENT".equals(log.getStatus())).count();
        BigDecimal approvedLeaveDays = leaveRequests.stream()
                .filter(leave -> "APPROVED".equals(leave.getStatus()))
                .filter(leave -> overlaps(leave, startDate, endDate))
                .map(LeaveRequest::getTotalDays)
                .filter(days -> days != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String previousScores = previousReviews.stream()
                .filter(previous -> !review.getId().equals(previous.getId()))
                .filter(previous -> previous.getFinalScore() != null)
                .map(previous -> previous.getFinalScore().stripTrailingZeros().toPlainString())
                .collect(Collectors.joining(", "));

        return String.format("""
                Mã nhân viên: %s
                Phòng ban: %s
                Chu kỳ: %s
                Trạng thái: %s
                Điểm tự đánh giá: %s
                Điểm mạnh tự đánh giá: %s
                Điểm cần cải thiện: %s
                Mục tiêu kỳ tới: %s
                Bản ghi KPI:
                %s
                Tóm tắt chấm công: số lần đi muộn=%d, số lần vắng=%d
                Tóm tắt nghỉ phép: số ngày nghỉ đã duyệt=%s
                Xu hướng hiệu suất: điểm các kỳ trước=[%s]
                """,
                safe(employee != null ? employee.getEmployeeCode() : null),
                employee != null && employee.getDepartment() != null ? safe(employee.getDepartment().getName()) : "",
                cycle != null ? safe(cycle.getName()) : "",
                safe(review.getStatus()),
                number(review.getSelfScore()),
                safe(review.getStrengths()),
                safe(review.getImprovements()),
                safe(review.getGoalsNext()),
                formatKpis(kpis),
                lateCount,
                absenceCount,
                approvedLeaveDays.stripTrailingZeros().toPlainString(),
                previousScores);
    }

    private String buildPrompt(String safeContext) {
        return "Bạn là trợ lý HRMPro hỗ trợ quản lý viết nháp đánh giá hiệu suất bằng tiếng Việt. "
                + "Chỉ đưa ra bản nháp để quản lý xem lại, không đưa kết luận phân biệt đối xử. "
                + "Chỉ trả về JSON hợp lệ với reviewerCommentDraft, goalsNextDraft, riskNotes.\n\n"
                + "Ngữ cảnh đã loại trừ dữ liệu nhạy cảm:\n" + safeContext;
    }

    private String formatKpis(List<KpiRecord> kpis) {
        if (kpis == null || kpis.isEmpty()) {
            return "- Không có bản ghi KPI";
        }
        return kpis.stream()
                .map(kpi -> String.format("- %s | trọng số=%s | mục tiêu=%s | thực tế=%s | điểm=%s",
                        safe(kpi.getKpiName()),
                        number(kpi.getWeight()),
                        safe(kpi.getTarget()),
                        safe(kpi.getActual()),
                        number(kpi.getScore())))
                .collect(Collectors.joining("\n"));
    }

    private boolean overlaps(LeaveRequest leave, LocalDate startDate, LocalDate endDate) {
        if (leave.getStartDate() == null || leave.getEndDate() == null) {
            return false;
        }
        return !leave.getEndDate().isBefore(startDate) && !leave.getStartDate().isAfter(endDate);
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

    private String number(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
