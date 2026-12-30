package com.hrmpro.module.dashboard.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.config.AiConfig;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.dashboard.dto.AiInsightDto;
import com.hrmpro.module.dashboard.dto.DashboardReportDto;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardAiInsightService {

    private static final String REQUEST_TYPE = "DASHBOARD_INSIGHTS";
    private static final String FEATURE_NAME = "dashboard-insights";
    private static final Set<String> ALLOWED_ROLES = Set.of("HR_ADMIN", "HR_STAFF", "MANAGER", "RECRUITER", "SUPER_ADMIN");

    private final ReportService reportService;
    private final AiPromptService aiPromptService;
    private final AiDataMaskingService maskingService;
    private final RedisTemplate<String, Object> redisTemplate;
    @Qualifier("aiCacheTtl")
    private final Duration aiCacheTtl;
    private final ObjectMapper objectMapper;

    public AiInsightDto generateInsights(Long employeeId, List<String> roles) {
        String requesterRole = primaryRole(roles);
        String cacheKey = cacheKey(employeeId, roles);
        Object cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached instanceof AiInsightDto cachedInsight) {
            return cachedInsight;
        }

        DashboardReportDto report = reportService.getDashboardReport(employeeId, roles);
        if (!hasOperationalData(report)) {
            AiInsightDto noDataInsight = noDataInsight();
            redisTemplate.opsForValue().set(cacheKey, noDataInsight, aiCacheTtl);
            return noDataInsight;
        }

        String context = maskingService.maskSensitiveText(buildContext(report));
        AiGenerationRequest request = AiGenerationRequest.builder()
                .type(REQUEST_TYPE)
                .featureName(FEATURE_NAME)
                .prompt(buildPrompt(context, requesterRole))
                .requesterEmployeeId(employeeId)
                .requesterRole(requesterRole)
                .allowedRoles(ALLOWED_ROLES)
                .metadata(Map.of("cacheKey", cacheKey))
                .build();

        AiInsightDto insight;
        try {
            AiGenerationResult result = aiPromptService.generate(request);
            insight = parseInsight(result.content());
            if (isBlank(insight.getGeneratedBy())) {
                insight.setGeneratedBy(result.provider());
            }
        } catch (AppException ex) {
            if (ex.getStatus() != HttpStatus.SERVICE_UNAVAILABLE) {
                throw ex;
            }
            insight = deterministicInsight(report);
        }
        redisTemplate.opsForValue().set(cacheKey, insight, aiCacheTtl);
        return insight;
    }

    private String buildContext(DashboardReportDto report) {
        return String.format("""
                totalEmployees=%s
                activeJobs=%s
                totalApplications=%s
                payrollCostBand=%s
                turnoverRate=%s
                deptHeadcounts=%s
                attendanceStats=%s
                recruitmentFunnels=%s
                recruitmentSources=%s
                """,
                number(report.getTotalEmployees()),
                number(report.getActiveJobs()),
                number(report.getTotalApplications()),
                payrollCostBand(report.getCurrentMonthPayrollCost()),
                report.getTurnoverRate() == null ? "0" : report.getTurnoverRate(),
                formatHeadcounts(report.getDeptHeadcounts()),
                formatAttendance(report.getDeptAttendanceStats()),
                formatFunnels(report.getRecruitmentFunnels()),
                formatSources(report.getRecruitmentSources()));
    }

    private String buildPrompt(String safeContext, String requesterRole) {
        return "Bạn là trợ lý phân tích dashboard HRMPro. Đưa ra gợi ý ngắn gọn bằng tiếng Việt cho vai trò "
                + requesterRole
                + ". Chỉ trả về JSON hợp lệ với summary, recommendations, riskHighlights, generatedBy. "
                + "Không thay đổi turnoverRate hiện tại và không đưa thông tin cá nhân nhân viên.\n\n"
                + safeContext;
    }

    private AiInsightDto parseInsight(String content) {
        try {
            AiInsightDto insight = objectMapper.readValue(extractJsonObject(content), AiInsightDto.class);
            if (isBlank(insight.getSummary())) {
                throw new AppException("Phản hồi gợi ý dashboard từ AI chưa đầy đủ", HttpStatus.BAD_GATEWAY);
            }
            if (insight.getRecommendations() == null) {
                insight.setRecommendations(List.of());
            }
            if (insight.getRiskHighlights() == null) {
                insight.setRiskHighlights(List.of());
            }
            return insight;
        } catch (JsonProcessingException ex) {
            throw new AppException("Phản hồi gợi ý dashboard từ AI không hợp lệ", HttpStatus.BAD_GATEWAY);
        }
    }

    private AiInsightDto noDataInsight() {
        return AiInsightDto.builder()
                .summary("Chưa có dữ liệu dashboard để tạo gợi ý chi tiết.")
                .recommendations(List.of("Cập nhật dữ liệu nhân sự, chấm công, tuyển dụng hoặc bảng lương để nhận gợi ý vận hành."))
                .riskHighlights(List.of())
                .generatedBy("deterministic")
                .build();
    }

    private AiInsightDto deterministicInsight(DashboardReportDto report) {
        return AiInsightDto.builder()
                .summary("Dashboard hiện có " + number(report.getTotalEmployees())
                        + " nhân viên, " + number(report.getActiveJobs())
                        + " vị trí đang tuyển và " + number(report.getTotalApplications())
                        + " hồ sơ ứng tuyển.")
                .recommendations(List.of(
                        "Kiểm tra các chỉ số tuyển dụng, chấm công và chi phí lương trước cuộc họp vận hành.",
                        "Bật cấu hình AI khi cần phân tích ngôn ngữ tự nhiên chi tiết hơn."
                ))
                .riskHighlights(List.of("AI đang tạm thời không khả dụng, gợi ý hiện tại được tạo từ quy tắc nội bộ."))
                .generatedBy("deterministic")
                .build();
    }

    private boolean hasOperationalData(DashboardReportDto report) {
        if (report == null) {
            return false;
        }
        return positive(report.getTotalEmployees())
                || positive(report.getActiveJobs())
                || positive(report.getTotalApplications())
                || notEmpty(report.getDeptHeadcounts())
                || notEmpty(report.getMonthlyPayrolls())
                || notEmpty(report.getDeptAttendanceStats())
                || notEmpty(report.getRecruitmentFunnels())
                || notEmpty(report.getRecruitmentSources());
    }

    private String cacheKey(Long employeeId, List<String> roles) {
        String roleKey = roles == null || roles.isEmpty()
                ? "ROLE_UNKNOWN"
                : roles.stream().sorted().collect(Collectors.joining("_"));
        return AiConfig.AI_CACHE_PREFIX + "dashboard-insights:" + employeeId + ":" + roleKey;
    }

    private String primaryRole(List<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return "EMPLOYEE";
        }
        return roles.stream()
                .filter(role -> role != null && role.startsWith("ROLE_"))
                .map(role -> role.substring("ROLE_".length()))
                .filter(ALLOWED_ROLES::contains)
                .findFirst()
                .orElse("EMPLOYEE");
    }

    private String payrollCostBand(BigDecimal cost) {
        if (cost == null || cost.signum() <= 0) {
            return "none";
        }
        BigDecimal million = BigDecimal.valueOf(1_000_000L);
        long roundedMillions = cost.divide(million, 0, java.math.RoundingMode.HALF_UP).longValue();
        return roundedMillions + "m-vnd";
    }

    private String formatHeadcounts(List<DashboardReportDto.DeptHeadcount> values) {
        if (values == null || values.isEmpty()) {
            return "none";
        }
        return values.stream()
                .map(item -> item.getDepartmentName() + ":" + item.getHeadcount())
                .collect(Collectors.joining("; "));
    }

    private String formatAttendance(List<DashboardReportDto.DeptAttendanceStats> values) {
        if (values == null || values.isEmpty()) {
            return "none";
        }
        return values.stream()
                .map(item -> "late=" + item.getLateCount() + ", absent=" + item.getAbsentCount())
                .collect(Collectors.joining("; "));
    }

    private String formatFunnels(List<DashboardReportDto.RecruitmentFunnel> values) {
        if (values == null || values.isEmpty()) {
            return "none";
        }
        return values.stream()
                .map(item -> item.getStage() + ":" + item.getCount())
                .collect(Collectors.joining("; "));
    }

    private String formatSources(List<DashboardReportDto.RecruitmentSource> values) {
        if (values == null || values.isEmpty()) {
            return "none";
        }
        return values.stream()
                .map(item -> item.getSource() + ":" + item.getCount())
                .collect(Collectors.joining("; "));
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

    private boolean notEmpty(List<?> values) {
        return values != null && !values.isEmpty();
    }

    private boolean positive(Long value) {
        return value != null && value > 0;
    }

    private String number(Long value) {
        return value == null ? "0" : value.toString();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
