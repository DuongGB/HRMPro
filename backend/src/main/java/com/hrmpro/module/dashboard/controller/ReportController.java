package com.hrmpro.module.dashboard.controller;

import com.hrmpro.common.dto.ApiResponse;
import com.hrmpro.module.auth.entity.UserPrincipal;
import com.hrmpro.module.attendance.dto.AttendanceAnomalyDto;
import com.hrmpro.module.attendance.service.AttendanceAnomalyService;
import com.hrmpro.module.dashboard.dto.AiInsightDto;
import com.hrmpro.module.dashboard.dto.DashboardReportDto;
import com.hrmpro.module.dashboard.dto.EmployeeDashboardDto;
import com.hrmpro.module.dashboard.service.DashboardAiInsightService;
import com.hrmpro.module.dashboard.service.ReportService;
import com.hrmpro.module.employee.dto.TurnoverRiskDto;
import com.hrmpro.module.employee.service.TurnoverRiskService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;
    private final DashboardAiInsightService dashboardAiInsightService;
    private final AttendanceAnomalyService attendanceAnomalyService;
    private final TurnoverRiskService turnoverRiskService;

    @GetMapping("/reports")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<DashboardReportDto>> getDashboardReport(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<String> roles = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());
        
        DashboardReportDto report = reportService.getDashboardReport(principal.getEmployeeId(), roles);
        return ResponseEntity.ok(ApiResponse.ok(report));
    }

    @GetMapping("/employee")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<EmployeeDashboardDto>> getEmployeeDashboard(
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal.getEmployeeId() == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Tài khoản này không liên kết với nhân viên"));
        }

        EmployeeDashboardDto dashboard = reportService.getEmployeeDashboard(principal.getEmployeeId());
        return ResponseEntity.ok(ApiResponse.ok("Lấy dashboard nhân viên thành công", dashboard));
    }

    @GetMapping("/ai-insights")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_STAFF', 'MANAGER', 'RECRUITER')")
    public ResponseEntity<ApiResponse<AiInsightDto>> getAiInsights(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<String> roles = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());

        AiInsightDto insight = dashboardAiInsightService.generateInsights(principal.getEmployeeId(), roles);
        return ResponseEntity.ok(ApiResponse.ok("Lấy AI dashboard insights thành công", insight));
    }

    @GetMapping("/attendance-anomalies")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_STAFF', 'MANAGER')")
    public ResponseEntity<ApiResponse<List<AttendanceAnomalyDto>>> getAttendanceAnomalies(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<String> roles = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());

        List<AttendanceAnomalyDto> anomalies = attendanceAnomalyService.getOpenAnomalies(principal.getEmployeeId(), roles);
        return ResponseEntity.ok(ApiResponse.ok("Lấy cảnh báo chấm công thành công", anomalies));
    }

    @GetMapping("/turnover-risk/readiness")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_STAFF')")
    public ResponseEntity<ApiResponse<TurnoverRiskDto.Readiness>> getTurnoverRiskReadiness() {
        TurnoverRiskDto.Readiness readiness = turnoverRiskService.getReadiness();
        return ResponseEntity.ok(ApiResponse.ok("Lấy trạng thái sẵn sàng dự báo nghỉ việc thành công", readiness));
    }

    @GetMapping("/turnover-risk")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_STAFF', 'MANAGER')")
    public ResponseEntity<ApiResponse<List<TurnoverRiskDto.RiskItem>>> getTurnoverRisks(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<String> roles = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());

        List<TurnoverRiskDto.RiskItem> risks = turnoverRiskService.getAtRiskEmployees(principal.getEmployeeId(), roles);
        return ResponseEntity.ok(ApiResponse.ok("Lấy danh sách rủi ro nghỉ việc thành công", risks));
    }
}
