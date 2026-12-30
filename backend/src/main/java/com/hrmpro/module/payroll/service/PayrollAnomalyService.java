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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PayrollAnomalyService {

    private static final BigDecimal SALARY_CHANGE_THRESHOLD = BigDecimal.valueOf(15);

    private final PayslipRepository payslipRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceSummaryRepository attendanceSummaryRepository;
    private final PayrollAnomalyRepository payrollAnomalyRepository;

    @Transactional
    public List<PayrollAnomaly> reviewRun(PayrollRun run) {
        List<Payslip> payslips = payslipRepository.findByPayrollRunId(run.getId());
        List<Employee> employees = employeeRepository.findAll();
        List<PayrollAnomaly> anomalies = new ArrayList<>();

        Map<Long, List<Payslip>> payslipsByEmployee = payslips.stream()
                .filter(p -> p.getEmployee() != null && p.getEmployee().getId() != null)
                .collect(Collectors.groupingBy(p -> p.getEmployee().getId()));

        detectMissingPayslips(run, employees, payslipsByEmployee, anomalies);
        detectDuplicatePayslips(run, payslipsByEmployee, anomalies);
        detectMissingInsurance(run, payslips, anomalies);
        detectAttendanceMismatch(run, payslips, anomalies);
        detectSalaryChangeWarnings(run, payslips, anomalies);
        detectOvertimeOutliers(run, payslips, anomalies);

        payrollAnomalyRepository.deleteByPayrollRunId(run.getId());
        if (!anomalies.isEmpty()) {
            payrollAnomalyRepository.saveAll(anomalies);
        }
        return anomalies;
    }

    public List<PayrollAnomaly> listByRun(Long payrollRunId) {
        return payrollAnomalyRepository.findByPayrollRunIdOrderBySeverityAscDetectedAtDesc(payrollRunId);
    }

    private void detectMissingPayslips(
            PayrollRun run,
            List<Employee> employees,
            Map<Long, List<Payslip>> payslipsByEmployee,
            List<PayrollAnomaly> anomalies
    ) {
        employees.stream()
                .filter(employee -> "ACTIVE".equals(employee.getStatus()) || "PROBATION".equals(employee.getStatus()))
                .filter(employee -> !payslipsByEmployee.containsKey(employee.getId()))
                .forEach(employee -> anomalies.add(anomaly(
                        run,
                        employee,
                        "MISSING_PAYSLIP",
                        "CRITICAL",
                        "Thiếu phiếu lương cho nhân viên active/probation: " + employee.getEmployeeCode()
                )));
    }

    private void detectDuplicatePayslips(
            PayrollRun run,
            Map<Long, List<Payslip>> payslipsByEmployee,
            List<PayrollAnomaly> anomalies
    ) {
        payslipsByEmployee.values().stream()
                .filter(employeePayslips -> employeePayslips.size() > 1)
                .map(employeePayslips -> employeePayslips.get(0).getEmployee())
                .forEach(employee -> anomalies.add(anomaly(
                        run,
                        employee,
                        "DUPLICATE_PAYSLIP",
                        "CRITICAL",
                        "Phát hiện nhiều phiếu lương trong cùng kỳ cho nhân viên: " + employee.getEmployeeCode()
                )));
    }

    private void detectMissingInsurance(PayrollRun run, List<Payslip> payslips, List<PayrollAnomaly> anomalies) {
        payslips.stream()
                .filter(payslip -> positive(payslip.getGrossSalary()) || positive(payslip.getBaseSalary()))
                .filter(payslip -> !positive(payslip.getSocialInsurance())
                        || !positive(payslip.getHealthInsurance())
                        || !positive(payslip.getUnemployment()))
                .forEach(payslip -> anomalies.add(anomaly(
                        run,
                        payslip.getEmployee(),
                        "MISSING_INSURANCE_DEDUCTION",
                        "CRITICAL",
                        "Thiếu khấu trừ bảo hiểm bắt buộc cho nhân viên: " + payslip.getEmployee().getEmployeeCode()
                )));
    }

    private void detectAttendanceMismatch(PayrollRun run, List<Payslip> payslips, List<PayrollAnomaly> anomalies) {
        for (Payslip payslip : payslips) {
            Employee employee = payslip.getEmployee();
            if (employee == null || employee.getId() == null || payslip.getActualWorkDays() == null) {
                continue;
            }
            attendanceSummaryRepository.findByEmployeeIdAndYearAndMonth(employee.getId(), run.getYear(), run.getMonth())
                    .map(AttendanceSummary::getActualDays)
                    .filter(actualDays -> actualDays != null && payslip.getActualWorkDays().compareTo(actualDays) != 0)
                    .ifPresent(actualDays -> anomalies.add(anomaly(
                            run,
                            employee,
                            "ATTENDANCE_MISMATCH",
                            "CRITICAL",
                            "Ngày công trên phiếu lương không khớp bảng chấm công cho nhân viên: " + employee.getEmployeeCode()
                    )));
        }
    }

    private void detectSalaryChangeWarnings(PayrollRun run, List<Payslip> payslips, List<PayrollAnomaly> anomalies) {
        YearMonth currentPeriod = YearMonth.of(run.getYear(), run.getMonth());
        for (Payslip current : payslips) {
            Employee employee = current.getEmployee();
            if (employee == null || employee.getId() == null || !positive(current.getNetSalary())) {
                continue;
            }

            Optional<Payslip> previous = payslipRepository.findByEmployeeId(employee.getId()).stream()
                    .filter(p -> p.getPayrollRun() != null)
                    .filter(p -> "PUBLISHED".equals(p.getPayrollRun().getStatus()))
                    .filter(p -> YearMonth.of(p.getPayrollRun().getYear(), p.getPayrollRun().getMonth()).isBefore(currentPeriod))
                    .max(Comparator.comparing(p -> YearMonth.of(p.getPayrollRun().getYear(), p.getPayrollRun().getMonth())));

            if (previous.isEmpty() || !positive(previous.get().getNetSalary())) {
                continue;
            }

            BigDecimal changePercent = current.getNetSalary()
                    .subtract(previous.get().getNetSalary())
                    .abs()
                    .multiply(BigDecimal.valueOf(100))
                    .divide(previous.get().getNetSalary(), 2, RoundingMode.HALF_UP);

            if (changePercent.compareTo(SALARY_CHANGE_THRESHOLD) > 0) {
                anomalies.add(anomaly(
                        run,
                        employee,
                        "SALARY_CHANGE_OVER_15_PERCENT",
                        "WARNING",
                        "Lương thực nhận thay đổi " + changePercent + "% so với kỳ lương đã phát hành gần nhất."
                ));
            }
        }
    }

    private void detectOvertimeOutliers(PayrollRun run, List<Payslip> payslips, List<PayrollAnomaly> anomalies) {
        Map<Long, Employee> employeesById = payslips.stream()
                .map(Payslip::getEmployee)
                .filter(Objects::nonNull)
                .filter(employee -> employee.getId() != null)
                .collect(Collectors.toMap(Employee::getId, Function.identity(), (left, right) -> left));

        Map<Long, List<AttendanceSummary>> summariesByEmployee = attendanceSummaryRepository.findAll().stream()
                .filter(summary -> summary.getEmployee() != null && summary.getEmployee().getId() != null)
                .collect(Collectors.groupingBy(summary -> summary.getEmployee().getId()));

        YearMonth currentPeriod = YearMonth.of(run.getYear(), run.getMonth());
        for (Map.Entry<Long, Employee> entry : employeesById.entrySet()) {
            List<AttendanceSummary> summaries = summariesByEmployee.getOrDefault(entry.getKey(), List.of());
            Optional<AttendanceSummary> current = summaries.stream()
                    .filter(summary -> Objects.equals(summary.getYear(), run.getYear()))
                    .filter(summary -> Objects.equals(summary.getMonth(), run.getMonth()))
                    .findFirst();

            List<BigDecimal> baseline = summaries.stream()
                    .filter(summary -> summary.getOvertimeHours() != null)
                    .filter(summary -> YearMonth.of(summary.getYear(), summary.getMonth()).isBefore(currentPeriod))
                    .map(AttendanceSummary::getOvertimeHours)
                    .toList();

            if (current.isEmpty() || current.get().getOvertimeHours() == null || baseline.size() < 3) {
                continue;
            }

            double average = baseline.stream().mapToDouble(BigDecimal::doubleValue).average().orElse(0);
            double variance = baseline.stream()
                    .mapToDouble(hours -> Math.pow(hours.doubleValue() - average, 2))
                    .average()
                    .orElse(0);
            double standardDeviation = Math.sqrt(variance);
            double threshold = average + (3 * standardDeviation);

            if (current.get().getOvertimeHours().doubleValue() > threshold) {
                anomalies.add(anomaly(
                        run,
                        entry.getValue(),
                        "OVERTIME_OUTLIER",
                        "WARNING",
                        "Giờ tăng ca vượt ngưỡng 3 độ lệch chuẩn so với lịch sử gần đây."
                ));
            }
        }
    }

    private PayrollAnomaly anomaly(PayrollRun run, Employee employee, String ruleCode, String severity, String message) {
        return PayrollAnomaly.builder()
                .payrollRun(run)
                .employee(employee)
                .ruleCode(ruleCode)
                .severity(severity)
                .message(message)
                .status("OPEN")
                .build();
    }

    private boolean positive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }
}
