package com.hrmpro.module.employee.service;

import com.hrmpro.module.attendance.entity.AttendanceSummary;
import com.hrmpro.module.attendance.repository.AttendanceSummaryRepository;
import com.hrmpro.module.employee.dto.TurnoverRiskDto;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.entity.EmployeeTurnoverRisk;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.employee.repository.EmployeeTurnoverRiskRepository;
import com.hrmpro.module.leave.entity.LeaveRequest;
import com.hrmpro.module.leave.repository.LeaveRequestRepository;
import com.hrmpro.module.payroll.entity.PayrollRun;
import com.hrmpro.module.payroll.entity.Payslip;
import com.hrmpro.module.payroll.repository.PayslipRepository;
import com.hrmpro.module.performance.entity.PerformanceReview;
import com.hrmpro.module.performance.repository.PerformanceReviewRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("TurnoverRiskService Unit Tests")
class TurnoverRiskServiceTest {

    @Mock private EmployeeRepository employeeRepository;
    @Mock private AttendanceSummaryRepository attendanceSummaryRepository;
    @Mock private LeaveRequestRepository leaveRequestRepository;
    @Mock private PerformanceReviewRepository performanceReviewRepository;
    @Mock private PayslipRepository payslipRepository;
    @Mock private EmployeeTurnoverRiskRepository turnoverRiskRepository;

    @InjectMocks
    private TurnoverRiskService turnoverRiskService;

    @Test
    @DisplayName("getReadiness — thiếu dữ liệu lịch sử thì predictive scoring bị tắt và trả missing signals")
    void getReadiness_WhenDataGateFails_DisablesPredictiveScoring() {
        when(employeeRepository.findAll()).thenReturn(List.of(
                employee(1L, "ACTIVE", LocalDate.now().minusYears(2), null, null),
                employee(2L, "PROBATION", LocalDate.now().minusMonths(2), null, null)
        ));
        when(attendanceSummaryRepository.findAll()).thenReturn(List.of(
                attendance(1L, 2026, 6, 20, 22, 1)
        ));
        when(performanceReviewRepository.findAll()).thenReturn(List.of());
        when(payslipRepository.findAll()).thenReturn(List.of());

        TurnoverRiskDto.Readiness readiness = turnoverRiskService.getReadiness();

        assertThat(readiness.isPredictiveEnabled()).isFalse();
        assertThat(readiness.getHistoricalMonths()).isEqualTo(1);
        assertThat(readiness.getActiveEmployees()).isEqualTo(2);
        assertThat(readiness.getTerminatedEmployees()).isZero();
        assertThat(readiness.getMissingSignals()).contains(
                "Cần dữ liệu của ít nhất 6 tháng",
                "Cần ít nhất 50 nhân sự hoạt động",
                "Cần dữ liệu nhân sự đã nghỉ",
                "Cần dữ liệu đánh giá hiệu suất",
                "Cần dữ liệu bảng lương"
        );
    }

    @Test
    @DisplayName("getAtRiskEmployees — tính điểm rule-based, giải thích top factors và persist kết quả")
    void getAtRiskEmployees_ReturnsExplainableRuleBasedRisksAndPersists() {
        Employee manager = employee(99L, "ACTIVE", LocalDate.now().minusYears(5), null, null);
        Employee risky = employee(10L, "ACTIVE", LocalDate.now().minusMonths(5), null, manager);
        Employee stable = employee(11L, "ACTIVE", LocalDate.now().minusYears(3), null, manager);

        when(employeeRepository.findAll()).thenReturn(List.of(risky, stable));
        when(attendanceSummaryRepository.findAll()).thenReturn(List.of(
                attendance(10L, 2026, 1, 21, 22, 0),
                attendance(10L, 2026, 2, 20, 22, 1),
                attendance(10L, 2026, 3, 18, 22, 2),
                attendance(10L, 2026, 4, 16, 22, 4),
                attendance(10L, 2026, 5, 14, 22, 5),
                attendance(10L, 2026, 6, 12, 22, 7),
                attendance(11L, 2026, 4, 21, 22, 0),
                attendance(11L, 2026, 5, 22, 22, 0),
                attendance(11L, 2026, 6, 22, 22, 0)
        ));
        when(leaveRequestRepository.findByEmployeeId(10L)).thenReturn(List.of(
                approvedLeave(10L, 3),
                approvedLeave(10L, 4),
                approvedLeave(10L, 5)
        ));
        when(leaveRequestRepository.findByEmployeeId(11L)).thenReturn(List.of());
        when(performanceReviewRepository.findByEmployeeId(10L)).thenReturn(List.of(
                review(10L, "COMPLETED", 4.0),
                review(10L, "COMPLETED", 2.2)
        ));
        when(performanceReviewRepository.findByEmployeeId(11L)).thenReturn(List.of(
                review(11L, "COMPLETED", 4.5)
        ));
        when(payslipRepository.findPublishedPayslipsByEmployeeId(10L)).thenReturn(List.of(
                payslip(10L, 2026, 6, 20_000_000),
                payslip(10L, 2026, 5, 20_000_000),
                payslip(10L, 2026, 4, 20_000_000)
        ));
        when(payslipRepository.findPublishedPayslipsByEmployeeId(11L)).thenReturn(List.of(
                payslip(11L, 2026, 6, 25_000_000),
                payslip(11L, 2026, 5, 24_000_000)
        ));
        when(turnoverRiskRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<TurnoverRiskDto.RiskItem> risks = turnoverRiskService.getAtRiskEmployees(null, List.of("ROLE_HR_ADMIN"));

        assertThat(risks).hasSize(2);
        assertThat(risks.get(0).getEmployeeId()).isEqualTo(10L);
        assertThat(risks.get(0).getRiskLevel()).isIn("HIGH", "CRITICAL");
        assertThat(risks.get(0).getTopFactors()).hasSizeLessThanOrEqualTo(3);
        assertThat(risks.get(0).getTopFactors()).anyMatch(f -> f.contains("chấm công"));
        assertThat(risks.get(0).getTopFactors()).anyMatch(f -> f.contains("hiệu suất"));

        ArgumentCaptor<List<EmployeeTurnoverRisk>> captor = ArgumentCaptor.forClass(List.class);
        verify(turnoverRiskRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue().get(0).getRiskScore()).isGreaterThan(captor.getValue().get(1).getRiskScore());
    }

    @Test
    @DisplayName("getAtRiskEmployees — manager chỉ thấy direct reports")
    void getAtRiskEmployees_ForManager_ReturnsOnlyDirectReports() {
        Employee manager = employee(99L, "ACTIVE", LocalDate.now().minusYears(5), null, null);
        Employee directReport = employee(10L, "ACTIVE", LocalDate.now().minusYears(1), null, manager);
        Employee otherEmployee = employee(11L, "ACTIVE", LocalDate.now().minusYears(1), null, null);

        when(employeeRepository.findAll()).thenReturn(List.of(directReport, otherEmployee));
        when(attendanceSummaryRepository.findAll()).thenReturn(List.of());
        when(leaveRequestRepository.findByEmployeeId(10L)).thenReturn(List.of());
        when(performanceReviewRepository.findByEmployeeId(10L)).thenReturn(List.of());
        when(payslipRepository.findPublishedPayslipsByEmployeeId(10L)).thenReturn(List.of());
        when(turnoverRiskRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<TurnoverRiskDto.RiskItem> risks = turnoverRiskService.getAtRiskEmployees(99L, List.of("ROLE_MANAGER"));

        assertThat(risks).extracting(TurnoverRiskDto.RiskItem::getEmployeeId).containsExactly(10L);
    }

    @Test
    @DisplayName("getAtRiskEmployees — cập nhật snapshot đã có trong cùng kỳ thay vì insert trùng")
    void getAtRiskEmployees_WhenCurrentPeriodSnapshotExists_UpdatesExistingSnapshot() {
        Employee employee = employee(14L, "ACTIVE", LocalDate.now().minusYears(1), null, null);
        String period = LocalDate.now().getYear() + "-" + String.format("%02d", LocalDate.now().getMonthValue());
        EmployeeTurnoverRisk existingSnapshot = EmployeeTurnoverRisk.builder()
                .id(500L)
                .employee(Employee.builder().id(14L).build())
                .period(period)
                .riskScore(20)
                .riskLevel("LOW")
                .topFactors("old")
                .build();

        when(employeeRepository.findAll()).thenReturn(List.of(employee));
        when(attendanceSummaryRepository.findAll()).thenReturn(List.of());
        when(leaveRequestRepository.findByEmployeeId(14L)).thenReturn(List.of());
        when(performanceReviewRepository.findByEmployeeId(14L)).thenReturn(List.of());
        when(payslipRepository.findPublishedPayslipsByEmployeeId(14L)).thenReturn(List.of());
        when(turnoverRiskRepository.findByPeriodOrderByRiskScoreDesc(period)).thenReturn(List.of(existingSnapshot));
        when(turnoverRiskRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        turnoverRiskService.getAtRiskEmployees(null, List.of("ROLE_HR_ADMIN"));

        ArgumentCaptor<List<EmployeeTurnoverRisk>> captor = ArgumentCaptor.forClass(List.class);
        verify(turnoverRiskRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().get(0).getId()).isEqualTo(500L);
        assertThat(captor.getValue().get(0).getEmployee().getId()).isEqualTo(14L);
        assertThat(captor.getValue().get(0).getPeriod()).isEqualTo(period);
    }

    private static Employee employee(Long id, String status, LocalDate hireDate, LocalDate terminationDate, Employee manager) {
        return Employee.builder()
                .id(id)
                .employeeCode("EMP-" + id)
                .firstName("Name" + id)
                .lastName("Employee")
                .email("emp" + id + "@hrmpro.test")
                .status(status)
                .hireDate(hireDate)
                .terminationDate(terminationDate)
                .manager(manager)
                .build();
    }

    private static AttendanceSummary attendance(Long employeeId, int year, int month, int actualDays, int workDays, int lateCount) {
        return AttendanceSummary.builder()
                .employee(Employee.builder().id(employeeId).build())
                .year(year)
                .month(month)
                .actualDays(BigDecimal.valueOf(actualDays))
                .workDays(BigDecimal.valueOf(workDays))
                .lateCount(lateCount)
                .build();
    }

    private static LeaveRequest approvedLeave(Long employeeId, int month) {
        return LeaveRequest.builder()
                .employee(Employee.builder().id(employeeId).build())
                .status("APPROVED")
                .startDate(LocalDate.of(2026, month, 1))
                .endDate(LocalDate.of(2026, month, 1))
                .totalDays(BigDecimal.ONE)
                .build();
    }

    private static PerformanceReview review(Long employeeId, String status, double finalScore) {
        return PerformanceReview.builder()
                .employee(Employee.builder().id(employeeId).build())
                .status(status)
                .finalScore(BigDecimal.valueOf(finalScore))
                .build();
    }

    private static Payslip payslip(Long employeeId, int year, int month, int netSalary) {
        return Payslip.builder()
                .employee(Employee.builder().id(employeeId).build())
                .payrollRun(PayrollRun.builder().year(year).month(month).status("PUBLISHED").build())
                .netSalary(BigDecimal.valueOf(netSalary))
                .build();
    }
}
