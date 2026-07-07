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
import com.hrmpro.module.payroll.entity.Payslip;
import com.hrmpro.module.payroll.repository.PayslipRepository;
import com.hrmpro.module.performance.entity.PerformanceReview;
import com.hrmpro.module.performance.repository.PerformanceReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TurnoverRiskService {

    private static final Set<String> HR_ROLES = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_HR_STAFF");

    private final EmployeeRepository employeeRepository;
    private final AttendanceSummaryRepository attendanceSummaryRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final PerformanceReviewRepository performanceReviewRepository;
    private final PayslipRepository payslipRepository;
    private final EmployeeTurnoverRiskRepository turnoverRiskRepository;

    public TurnoverRiskDto.Readiness getReadiness() {
        List<Employee> employees = employeeRepository.findAll();
        List<AttendanceSummary> attendanceSummaries = attendanceSummaryRepository.findAll();
        int historicalMonths = countHistoricalMonths(attendanceSummaries);
        long activeEmployees = employees.stream().filter(this::isActive).count();
        long terminatedEmployees = employees.stream().filter(this::isTerminated).count();

        List<String> missingSignals = new ArrayList<>();
        if (historicalMonths < 6) {
            missingSignals.add("Need at least 6 months of historical data");
        }
        if (activeEmployees < 50) {
            missingSignals.add("Need at least 50 active employees");
        }
        if (terminatedEmployees == 0) {
            missingSignals.add("Need terminated employee history");
        }
        if (performanceReviewRepository.findAll().isEmpty()) {
            missingSignals.add("Need performance history");
        }
        if (payslipRepository.findAll().isEmpty()) {
            missingSignals.add("Need payroll history");
        }

        return TurnoverRiskDto.Readiness.builder()
                .historicalMonths(historicalMonths)
                .activeEmployees(activeEmployees)
                .terminatedEmployees(terminatedEmployees)
                .predictiveEnabled(missingSignals.isEmpty())
                .missingSignals(missingSignals)
                .build();
    }

    public List<TurnoverRiskDto.RiskItem> getAtRiskEmployees(Long requesterEmployeeId, List<String> roles) {
        boolean hrUser = roles != null && roles.stream().anyMatch(HR_ROLES::contains);
        boolean managerUser = roles != null && roles.contains("ROLE_MANAGER");
        List<Employee> employees = employeeRepository.findAll();
        List<AttendanceSummary> allAttendance = attendanceSummaryRepository.findAll();
        String period = LocalDate.now().getYear() + "-" + String.format("%02d", LocalDate.now().getMonthValue());
        LocalDateTime generatedAt = LocalDateTime.now();

        List<TurnoverRiskDto.RiskItem> items = employees.stream()
                .filter(this::isActive)
                .filter(employee -> hrUser || (managerUser && isDirectReport(employee, requesterEmployeeId)))
                .map(employee -> scoreEmployee(employee, employees, allAttendance, period, generatedAt))
                .sorted(Comparator.comparing(TurnoverRiskDto.RiskItem::getRiskScore).reversed())
                .toList();

        List<EmployeeTurnoverRisk> snapshots = items.stream()
                .map(this::toEntity)
                .toList();
        turnoverRiskRepository.saveAll(snapshots);
        return items;
    }

    private TurnoverRiskDto.RiskItem scoreEmployee(Employee employee, List<Employee> employees, List<AttendanceSummary> allAttendance,
                                                   String period, LocalDateTime generatedAt) {
        List<Factor> factors = new ArrayList<>();
        List<AttendanceSummary> attendance = allAttendance.stream()
                .filter(summary -> summary.getEmployee() != null && Objects.equals(summary.getEmployee().getId(), employee.getId()))
                .sorted(Comparator.comparingInt((AttendanceSummary s) -> s.getYear() == null ? 0 : s.getYear())
                        .thenComparingInt(s -> s.getMonth() == null ? 0 : s.getMonth()))
                .toList();

        addAttendanceFactors(factors, attendance);
        addLeaveFactor(factors, employee);
        addPerformanceFactor(factors, employee);
        addTenureFactor(factors, employee);
        addSalaryFactor(factors, employee);
        addDepartmentTurnoverFactor(factors, employee, employees);
        if ("PROBATION".equals(employee.getStatus())) {
            factors.add(new Factor("Employment status: probation employee still in early retention window", 10));
        }

        int score = Math.min(100, factors.stream().mapToInt(Factor::points).sum());
        List<String> topFactors = factors.stream()
                .sorted(Comparator.comparingInt(Factor::points).reversed())
                .limit(3)
                .map(Factor::message)
                .toList();

        return TurnoverRiskDto.RiskItem.builder()
                .employeeId(employee.getId())
                .employeeCode(employee.getEmployeeCode())
                .employeeName(employee.getFullName())
                .managerId(employee.getManager() == null ? null : employee.getManager().getId())
                .departmentName(employee.getDepartment() == null ? null : employee.getDepartment().getName())
                .riskScore(score)
                .riskLevel(riskLevel(score))
                .topFactors(topFactors)
                .period(period)
                .generatedAt(generatedAt)
                .build();
    }

    private void addAttendanceFactors(List<Factor> factors, List<AttendanceSummary> attendance) {
        if (attendance.isEmpty()) {
            return;
        }
        List<AttendanceSummary> recent = attendance.stream()
                .skip(Math.max(0, attendance.size() - 3))
                .toList();
        BigDecimal recentRatio = averageAttendanceRatio(recent);
        BigDecimal earlierRatio = averageAttendanceRatio(attendance.stream()
                .limit(Math.max(1, attendance.size() - recent.size()))
                .toList());
        if (recentRatio.compareTo(BigDecimal.valueOf(0.75)) < 0) {
            factors.add(new Factor("Attendance ratio below 75% in recent months", 35));
        } else if (earlierRatio.subtract(recentRatio).compareTo(BigDecimal.valueOf(0.15)) > 0) {
            factors.add(new Factor("Attendance trend declined by more than 15 percentage points", 25));
        }

        int recentLateCount = recent.stream().mapToInt(s -> s.getLateCount() == null ? 0 : s.getLateCount()).sum();
        if (recentLateCount >= 5) {
            factors.add(new Factor("Attendance late count increased in recent months", 20));
        }
    }

    private void addLeaveFactor(List<Factor> factors, Employee employee) {
        long approvedLeaves = leaveRequestRepository.findByEmployeeId(employee.getId()).stream()
                .filter(request -> "APPROVED".equals(request.getStatus()))
                .filter(request -> request.getStartDate() == null || !request.getStartDate().isBefore(LocalDate.now().minusMonths(6)))
                .count();
        if (approvedLeaves >= 3) {
            factors.add(new Factor("Leave frequency high in the last 6 months", 15));
        }
    }

    private void addPerformanceFactor(List<Factor> factors, Employee employee) {
        List<PerformanceReview> reviews = performanceReviewRepository.findByEmployeeId(employee.getId()).stream()
                .filter(review -> review.getFinalScore() != null)
                .filter(review -> "COMPLETED".equals(review.getStatus()))
                .toList();
        if (reviews.isEmpty()) {
            return;
        }
        BigDecimal first = reviews.get(0).getFinalScore();
        BigDecimal latest = reviews.get(reviews.size() - 1).getFinalScore();
        if (latest.compareTo(BigDecimal.valueOf(2.5)) <= 0) {
            factors.add(new Factor("Performance score is below retention threshold", 25));
        } else if (first.subtract(latest).compareTo(BigDecimal.ONE) > 0) {
            factors.add(new Factor("Performance trend declined significantly", 20));
        }
    }

    private void addTenureFactor(List<Factor> factors, Employee employee) {
        if (employee.getHireDate() != null && employee.getHireDate().isAfter(LocalDate.now().minusMonths(6))) {
            factors.add(new Factor("Tenure under 6 months increases early attrition risk", 10));
        }
    }

    private void addSalaryFactor(List<Factor> factors, Employee employee) {
        List<Payslip> payslips = payslipRepository.findPublishedPayslipsByEmployeeId(employee.getId());
        if (payslips.size() < 3) {
            return;
        }
        BigDecimal first = safeMoney(payslips.get(Math.min(2, payslips.size() - 1)).getNetSalary());
        BigDecimal latest = safeMoney(payslips.get(0).getNetSalary());
        if (first.signum() > 0) {
            BigDecimal change = latest.subtract(first).abs().divide(first, 4, RoundingMode.HALF_UP);
            if (change.compareTo(BigDecimal.valueOf(0.02)) < 0) {
                factors.add(new Factor("Salary stagnation across recent payroll periods", 15));
            }
        }
    }

    private void addDepartmentTurnoverFactor(List<Factor> factors, Employee employee, List<Employee> employees) {
        if (employee.getDepartment() == null) {
            return;
        }
        List<Employee> departmentEmployees = employees.stream()
                .filter(candidate -> candidate.getDepartment() != null)
                .filter(candidate -> Objects.equals(candidate.getDepartment().getId(), employee.getDepartment().getId()))
                .toList();
        if (departmentEmployees.size() < 3) {
            return;
        }
        long terminated = departmentEmployees.stream().filter(this::isTerminated).count();
        if (terminated * 100.0 / departmentEmployees.size() >= 20.0) {
            factors.add(new Factor("Department turnover is elevated this year", 15));
        }
    }

    private EmployeeTurnoverRisk toEntity(TurnoverRiskDto.RiskItem item) {
        return EmployeeTurnoverRisk.builder()
                .employee(Employee.builder().id(item.getEmployeeId()).build())
                .riskScore(item.getRiskScore())
                .riskLevel(item.getRiskLevel())
                .topFactors(String.join(" | ", item.getTopFactors()))
                .period(item.getPeriod())
                .generatedAt(item.getGeneratedAt())
                .build();
    }

    private BigDecimal averageAttendanceRatio(List<AttendanceSummary> summaries) {
        if (summaries.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return summaries.stream()
                .map(summary -> {
                    BigDecimal workDays = summary.getWorkDays() == null ? BigDecimal.ZERO : summary.getWorkDays();
                    if (workDays.signum() <= 0) {
                        return BigDecimal.ZERO;
                    }
                    BigDecimal actualDays = summary.getActualDays() == null ? BigDecimal.ZERO : summary.getActualDays();
                    return actualDays.divide(workDays, 4, RoundingMode.HALF_UP);
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(summaries.size()), 4, RoundingMode.HALF_UP);
    }

    private int countHistoricalMonths(List<AttendanceSummary> attendanceSummaries) {
        Set<String> months = new HashSet<>();
        for (AttendanceSummary summary : attendanceSummaries) {
            if (summary.getYear() != null && summary.getMonth() != null) {
                months.add(summary.getYear() + "-" + summary.getMonth());
            }
        }
        return months.size();
    }

    private boolean isActive(Employee employee) {
        return "ACTIVE".equals(employee.getStatus()) || "PROBATION".equals(employee.getStatus());
    }

    private boolean isTerminated(Employee employee) {
        return "TERMINATED".equals(employee.getStatus()) || employee.getTerminationDate() != null;
    }

    private boolean isDirectReport(Employee employee, Long managerId) {
        return managerId != null
                && employee.getManager() != null
                && Objects.equals(employee.getManager().getId(), managerId);
    }

    private String riskLevel(int score) {
        if (score >= 80) {
            return "CRITICAL";
        }
        if (score >= 60) {
            return "HIGH";
        }
        if (score >= 35) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private BigDecimal safeMoney(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private record Factor(String message, int points) {
    }
}
