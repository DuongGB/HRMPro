package com.hrmpro.module.dashboard.controller;

import com.hrmpro.config.TestSecurityConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.config.SecurityConfig;
import com.hrmpro.config.HrmSecurityEvaluator;
import com.hrmpro.module.auth.entity.UserPrincipal;
import com.hrmpro.module.attendance.service.AttendanceAnomalyService;
import com.hrmpro.module.dashboard.dto.AiInsightDto;
import com.hrmpro.module.dashboard.dto.DashboardReportDto;
import com.hrmpro.module.dashboard.dto.EmployeeDashboardDto;
import com.hrmpro.module.dashboard.service.DashboardAiInsightService;
import com.hrmpro.module.dashboard.service.ReportService;
import com.hrmpro.module.employee.dto.TurnoverRiskDto;
import com.hrmpro.module.employee.service.TurnoverRiskService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReportController.class)
@Import({SecurityConfig.class, TestSecurityConfig.class})
@ActiveProfiles("test")
@DisplayName("ReportController Integration Tests (MockMvc)")
class ReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ReportService reportService;

    @MockBean
    private DashboardAiInsightService dashboardAiInsightService;

    @MockBean
    private AttendanceAnomalyService attendanceAnomalyService;

    @MockBean
    private TurnoverRiskService turnoverRiskService;


    @MockBean(name = "hrmSecurity")
    private HrmSecurityEvaluator hrmSecurity;


    @Test
    @DisplayName("GET /api/v1/dashboard/reports — thành công → 200")
    void getDashboardReport_Success() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("admin")
                .employeeId(10L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_HR_ADMIN")))
                .build();

        DashboardReportDto dto = DashboardReportDto.builder()
                .totalEmployees(50L)
                .activeJobs(5L)
                .totalApplications(20L)
                .build();

        when(reportService.getDashboardReport(eq(10L), any())).thenReturn(dto);

        mockMvc.perform(get("/api/v1/dashboard/reports")
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalEmployees").value(50L))
                .andExpect(jsonPath("$.data.activeJobs").value(5L));
    }

    @Test
    @DisplayName("GET /api/v1/dashboard/employee — thành công → 200")
    void getEmployeeDashboard_Success() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("employee1")
                .employeeId(10L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")))
                .build();

        EmployeeDashboardDto dto = EmployeeDashboardDto.builder()
                .totalLeaveDays(BigDecimal.valueOf(12.0))
                .remainingLeaveDays(BigDecimal.valueOf(10.0))
                .build();

        when(reportService.getEmployeeDashboard(10L)).thenReturn(dto);

        mockMvc.perform(get("/api/v1/dashboard/employee")
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalLeaveDays").value(12.0));
    }

    @Test
    @DisplayName("GET /api/v1/dashboard/ai-insights — HR thành công → 200")
    void getAiInsights_HrSuccess() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("admin")
                .employeeId(10L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_HR_ADMIN")))
                .build();
        AiInsightDto dto = AiInsightDto.builder()
                .summary("Dashboard insight summary")
                .recommendations(List.of("Review recruiting funnel"))
                .riskHighlights(List.of("Payroll trend changed"))
                .generatedBy("mock")
                .build();

        when(dashboardAiInsightService.generateInsights(eq(10L), any())).thenReturn(dto);

        mockMvc.perform(get("/api/v1/dashboard/ai-insights")
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary").value("Dashboard insight summary"))
                .andExpect(jsonPath("$.data.recommendations[0]").value("Review recruiting funnel"));
    }

    @Test
    @DisplayName("GET /api/v1/dashboard/turnover-risk/readiness — HR thành công → 200")
    void getTurnoverRiskReadiness_HrSuccess() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("admin")
                .employeeId(10L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_HR_ADMIN")))
                .build();
        TurnoverRiskDto.Readiness readiness = TurnoverRiskDto.Readiness.builder()
                .historicalMonths(3)
                .activeEmployees(20)
                .terminatedEmployees(1)
                .predictiveEnabled(false)
                .missingSignals(List.of("Need at least 6 months of historical data"))
                .build();

        when(turnoverRiskService.getReadiness()).thenReturn(readiness);

        mockMvc.perform(get("/api/v1/dashboard/turnover-risk/readiness")
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.predictiveEnabled").value(false))
                .andExpect(jsonPath("$.data.missingSignals[0]").value("Need at least 6 months of historical data"));
    }

    @Test
    @DisplayName("GET /api/v1/dashboard/turnover-risk — Manager thành công → 200")
    void getTurnoverRisks_ManagerSuccess() throws Exception {
        UserPrincipal principal = UserPrincipal.builder()
                .id(1L)
                .username("manager")
                .employeeId(99L)
                .isActive(true)
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_MANAGER")))
                .build();
        TurnoverRiskDto.RiskItem risk = TurnoverRiskDto.RiskItem.builder()
                .employeeId(10L)
                .employeeName("Employee Name")
                .riskScore(72)
                .riskLevel("HIGH")
                .topFactors(List.of("Attendance ratio below 75% in recent months"))
                .build();

        when(turnoverRiskService.getAtRiskEmployees(eq(99L), any())).thenReturn(List.of(risk));

        mockMvc.perform(get("/api/v1/dashboard/turnover-risk")
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].employeeId").value(10L))
                .andExpect(jsonPath("$.data[0].riskLevel").value("HIGH"));
    }
}
