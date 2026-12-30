package com.hrmpro.module.payroll.service;

import com.hrmpro.module.attendance.entity.AttendanceSummary;
import com.hrmpro.module.attendance.repository.AttendanceSummaryRepository;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.payroll.entity.PayrollAnomaly;
import com.hrmpro.module.payroll.entity.PayrollRun;
import com.hrmpro.module.payroll.entity.Payslip;
import com.hrmpro.module.payroll.repository.PayrollAnomalyRepository;
import com.hrmpro.module.payroll.repository.PayslipRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PayrollAnomalyService Unit Tests")
class PayrollAnomalyServiceTest {

    @Mock private PayslipRepository payslipRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private AttendanceSummaryRepository attendanceSummaryRepository;
    @Mock private PayrollAnomalyRepository payrollAnomalyRepository;

    @InjectMocks
    private PayrollAnomalyService payrollAnomalyService;

    @Test
    @DisplayName("reviewRun — phát hiện critical anomalies trước khi publish")
    void reviewRun_detectsCriticalAnomalies() {
        PayrollRun run = PayrollRun.builder().id(10L).year(2026).month(6).status("COMPLETED").build();
        Employee activeWithoutPayslip = employee(1L, "EMP001", "ACTIVE");
        Employee duplicateEmployee = employee(2L, "EMP002", "ACTIVE");
        Employee insuranceEmployee = employee(3L, "EMP003", "ACTIVE");
        Employee mismatchEmployee = employee(4L, "EMP004", "ACTIVE");

        Payslip duplicateOne = payslip(run, duplicateEmployee, 20_000_000, 22, 22);
        Payslip duplicateTwo = payslip(run, duplicateEmployee, 20_000_000, 22, 22);
        Payslip missingInsurance = payslip(run, insuranceEmployee, 18_000_000, 22, 22);
        missingInsurance.setSocialInsurance(BigDecimal.ZERO);
        missingInsurance.setHealthInsurance(BigDecimal.ZERO);
        missingInsurance.setUnemployment(BigDecimal.ZERO);
        Payslip attendanceMismatch = payslip(run, mismatchEmployee, 18_000_000, 20, 22);

        when(employeeRepository.findAll()).thenReturn(List.of(
                activeWithoutPayslip,
                duplicateEmployee,
                insuranceEmployee,
                mismatchEmployee
        ));
        when(payslipRepository.findByPayrollRunId(10L)).thenReturn(List.of(
                duplicateOne,
                duplicateTwo,
                missingInsurance,
                attendanceMismatch
        ));
        when(attendanceSummaryRepository.findByEmployeeIdAndYearAndMonth(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.eq(2026), org.mockito.ArgumentMatchers.eq(6)))
                .thenAnswer(invocation -> {
                    Long employeeId = invocation.getArgument(0);
                    if (employeeId.equals(4L)) {
                        return Optional.of(AttendanceSummary.builder()
                                .employee(mismatchEmployee)
                                .year(2026)
                                .month(6)
                                .actualDays(BigDecimal.valueOf(18))
                                .workDays(BigDecimal.valueOf(22))
                                .build());
                    }
                    return Optional.empty();
                });

        List<PayrollAnomaly> anomalies = payrollAnomalyService.reviewRun(run);

        assertThat(anomalies)
                .extracting(PayrollAnomaly::getRuleCode)
                .contains(
                        "MISSING_PAYSLIP",
                        "DUPLICATE_PAYSLIP",
                        "MISSING_INSURANCE_DEDUCTION",
                        "ATTENDANCE_MISMATCH"
                );
        assertThat(anomalies).allMatch(a -> "CRITICAL".equals(a.getSeverity()));
    }

    @Test
    @DisplayName("reviewRun — phát hiện warning salary spike/drop và overtime outlier")
    void reviewRun_detectsWarnings() {
        PayrollRun run = PayrollRun.builder().id(10L).year(2026).month(6).status("COMPLETED").build();
        PayrollRun previousRun = PayrollRun.builder().id(9L).year(2026).month(5).status("PUBLISHED").build();
        Employee salarySpikeEmployee = employee(2L, "EMP002", "ACTIVE");
        Employee overtimeEmployee = employee(3L, "EMP003", "ACTIVE");

        Payslip currentSalary = payslip(run, salarySpikeEmployee, 24_000_000, 22, 22);
        Payslip previousSalary = payslip(previousRun, salarySpikeEmployee, 20_000_000, 22, 22);
        Payslip overtimePayslip = payslip(run, overtimeEmployee, 18_000_000, 22, 22);

        when(employeeRepository.findAll()).thenReturn(List.of(salarySpikeEmployee, overtimeEmployee));
        when(payslipRepository.findByPayrollRunId(10L)).thenReturn(List.of(currentSalary, overtimePayslip));
        when(payslipRepository.findByEmployeeId(2L)).thenReturn(List.of(previousSalary, currentSalary));
        when(payslipRepository.findByEmployeeId(3L)).thenReturn(List.of(overtimePayslip));
        when(attendanceSummaryRepository.findAll()).thenReturn(List.of(
                AttendanceSummary.builder().employee(overtimeEmployee).year(2026).month(1).overtimeHours(BigDecimal.valueOf(5)).build(),
                AttendanceSummary.builder().employee(overtimeEmployee).year(2026).month(2).overtimeHours(BigDecimal.valueOf(6)).build(),
                AttendanceSummary.builder().employee(overtimeEmployee).year(2026).month(3).overtimeHours(BigDecimal.valueOf(4)).build(),
                AttendanceSummary.builder().employee(overtimeEmployee).year(2026).month(4).overtimeHours(BigDecimal.valueOf(5)).build(),
                AttendanceSummary.builder().employee(overtimeEmployee).year(2026).month(5).overtimeHours(BigDecimal.valueOf(6)).build(),
                AttendanceSummary.builder().employee(overtimeEmployee).year(2026).month(6).overtimeHours(BigDecimal.valueOf(30)).build()
        ));

        List<PayrollAnomaly> anomalies = payrollAnomalyService.reviewRun(run);

        assertThat(anomalies)
                .extracting(PayrollAnomaly::getRuleCode)
                .contains("SALARY_CHANGE_OVER_15_PERCENT", "OVERTIME_OUTLIER");
        assertThat(anomalies).allMatch(a -> "WARNING".equals(a.getSeverity()));
    }

    private Employee employee(Long id, String code, String status) {
        return Employee.builder()
                .id(id)
                .employeeCode(code)
                .firstName(code)
                .lastName("Employee")
                .status(status)
                .build();
    }

    private Payslip payslip(PayrollRun run, Employee employee, long netSalary, int actualDays, int standardDays) {
        return Payslip.builder()
                .payrollRun(run)
                .employee(employee)
                .baseSalary(BigDecimal.valueOf(netSalary))
                .grossSalary(BigDecimal.valueOf(netSalary))
                .socialInsurance(BigDecimal.valueOf(1_000_000))
                .healthInsurance(BigDecimal.valueOf(200_000))
                .unemployment(BigDecimal.valueOf(100_000))
                .personalIncomeTax(BigDecimal.ZERO)
                .otherDeductions(BigDecimal.ZERO)
                .netSalary(BigDecimal.valueOf(netSalary))
                .actualWorkDays(BigDecimal.valueOf(actualDays))
                .standardWorkDays(BigDecimal.valueOf(standardDays))
                .build();
    }
}
