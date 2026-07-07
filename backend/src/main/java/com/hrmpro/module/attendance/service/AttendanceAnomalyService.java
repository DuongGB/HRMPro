package com.hrmpro.module.attendance.service;

import com.hrmpro.module.auth.entity.User;
import com.hrmpro.module.auth.enums.RoleType;
import com.hrmpro.module.auth.repository.UserRepository;
import com.hrmpro.module.attendance.dto.AttendanceAnomalyDto;
import com.hrmpro.module.attendance.entity.AttendanceAnomaly;
import com.hrmpro.module.attendance.entity.AttendanceLog;
import com.hrmpro.module.attendance.entity.AttendanceSummary;
import com.hrmpro.module.attendance.repository.AttendanceAnomalyRepository;
import com.hrmpro.module.attendance.repository.AttendanceLogRepository;
import com.hrmpro.module.attendance.repository.AttendanceSummaryRepository;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.employee.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AttendanceAnomalyService {

    private static final String STATUS_OPEN = "OPEN";
    private static final String SEVERITY_MEDIUM = "MEDIUM";
    private static final String SEVERITY_HIGH = "HIGH";

    private final AttendanceSummaryRepository attendanceSummaryRepository;
    private final AttendanceLogRepository attendanceLogRepository;
    private final AttendanceAnomalyRepository attendanceAnomalyRepository;
    @SuppressWarnings("unused")
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Transactional
    public List<AttendanceAnomaly> detectDailyAnomalies() {
        LocalDate today = LocalDate.now();
        LocalDate periodStart = today.withDayOfMonth(1);
        LocalDate periodEnd = today;
        List<AttendanceSummary> summaries = attendanceSummaryRepository.findAll();
        List<AttendanceSummary> currentSummaries = summaries.stream()
                .filter(summary -> Objects.equals(summary.getYear(), today.getYear()))
                .filter(summary -> Objects.equals(summary.getMonth(), today.getMonthValue()))
                .toList();
        List<AttendanceAnomaly> created = new ArrayList<>();

        for (AttendanceSummary summary : currentSummaries) {
            Employee employee = summary.getEmployee();
            if (employee == null || employee.getId() == null) {
                continue;
            }
            List<AttendanceLog> logs = attendanceLogRepository.findByEmployeeIdAndWorkDateBetween(employee.getId(), periodStart, periodEnd);

            addLateCountAnomaly(summary, periodStart, periodEnd, created);
            addMondayFridayAbsenceAnomaly(employee, logs, periodStart, periodEnd, created);
            addGhostAttendanceAnomaly(employee, logs, periodStart, periodEnd, created);
            addWeeklyOvertimeAnomaly(employee, logs, periodStart, periodEnd, created);
            addActualDaysDropAnomaly(summary, summaries, periodStart, periodEnd, created);
        }

        return created;
    }

    public List<AttendanceAnomalyDto> getOpenAnomalies(Long requesterEmployeeId, List<String> roles) {
        boolean managerOnly = roles != null
                && roles.contains("ROLE_MANAGER")
                && roles.stream().noneMatch(role -> role.equals("ROLE_SUPER_ADMIN") || role.equals("ROLE_HR_ADMIN") || role.equals("ROLE_HR_STAFF"));
        Long managerId = managerOnly ? requesterEmployeeId : null;
        return attendanceAnomalyRepository.findOpenAnomalies(managerId).stream()
                .map(this::toDto)
                .toList();
    }

    private void addLateCountAnomaly(AttendanceSummary summary, LocalDate periodStart, LocalDate periodEnd, List<AttendanceAnomaly> created) {
        Integer lateCount = summary.getLateCount();
        if (lateCount != null && lateCount >= 5) {
            createIfAbsent(summary.getEmployee(), "MONTHLY_LATE_COUNT", SEVERITY_MEDIUM, periodStart, periodEnd,
                    "Nhan vien co " + lateCount + " lan di muon trong thang hien tai.", created);
        }
    }

    private void addMondayFridayAbsenceAnomaly(Employee employee, List<AttendanceLog> logs, LocalDate periodStart, LocalDate periodEnd, List<AttendanceAnomaly> created) {
        long count = logs.stream()
                .filter(log -> "ABSENT".equals(log.getStatus()))
                .filter(log -> log.getWorkDate() != null)
                .filter(log -> log.getWorkDate().getDayOfWeek() == DayOfWeek.MONDAY || log.getWorkDate().getDayOfWeek() == DayOfWeek.FRIDAY)
                .count();
        if (count >= 3) {
            createIfAbsent(employee, "MONDAY_FRIDAY_ABSENCE_PATTERN", SEVERITY_MEDIUM, periodStart, periodEnd,
                    "Co " + count + " ngay vang vao thu Hai/thu Sau trong thang.", created);
        }
    }

    private void addGhostAttendanceAnomaly(Employee employee, List<AttendanceLog> logs, LocalDate periodStart, LocalDate periodEnd, List<AttendanceAnomaly> created) {
        boolean hasGhostLog = logs.stream().anyMatch(log -> {
            if (log.getCheckIn() == null || log.getCheckOut() == null) {
                return false;
            }
            long workedMinutes = Duration.between(log.getCheckIn(), log.getCheckOut()).toMinutes();
            return workedMinutes > 0 && workedMinutes < 120;
        });
        if (hasGhostLog) {
            createIfAbsent(employee, "GHOST_ATTENDANCE", SEVERITY_HIGH, periodStart, periodEnd,
                    "Co ban ghi cham cong duoi 2 gio lam viec trong ngay.", created);
        }
    }

    private void addWeeklyOvertimeAnomaly(Employee employee, List<AttendanceLog> logs, LocalDate periodStart, LocalDate periodEnd, List<AttendanceAnomaly> created) {
        WeekFields weekFields = WeekFields.of(Locale.getDefault());
        Map<String, Long> weeklyMinutes = logs.stream()
                .filter(log -> log.getWorkDate() != null && log.getCheckIn() != null && log.getCheckOut() != null)
                .collect(Collectors.groupingBy(
                        log -> log.getWorkDate().get(weekFields.weekBasedYear()) + "-" + log.getWorkDate().get(weekFields.weekOfWeekBasedYear()),
                        Collectors.summingLong(log -> Math.max(0, Duration.between(log.getCheckIn(), log.getCheckOut()).toMinutes()))
                ));
        long highWeeks = weeklyMinutes.values().stream().filter(minutes -> minutes > 20L * 60L).count();
        if (highWeeks >= 2) {
            createIfAbsent(employee, "WEEKLY_OVERTIME", SEVERITY_HIGH, periodStart, periodEnd,
                    "Tong gio lam viec vuot 20 gio/tuan trong " + highWeeks + " tuan.", created);
        }
    }

    private void addActualDaysDropAnomaly(
            AttendanceSummary current,
            List<AttendanceSummary> allSummaries,
            LocalDate periodStart,
            LocalDate periodEnd,
            List<AttendanceAnomaly> created
    ) {
        Employee employee = current.getEmployee();
        BigDecimal currentActual = current.getActualDays();
        if (employee == null || currentActual == null) {
            return;
        }
        List<BigDecimal> previousActualDays = allSummaries.stream()
                .filter(summary -> summary.getEmployee() != null && Objects.equals(summary.getEmployee().getId(), employee.getId()))
                .filter(summary -> !Objects.equals(summary.getYear(), current.getYear()) || !Objects.equals(summary.getMonth(), current.getMonth()))
                .map(AttendanceSummary::getActualDays)
                .filter(Objects::nonNull)
                .limit(3)
                .toList();
        if (previousActualDays.size() < 3) {
            return;
        }
        BigDecimal average = previousActualDays.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(previousActualDays.size()), 2, java.math.RoundingMode.HALF_UP);
        if (average.signum() > 0 && currentActual.compareTo(average.multiply(BigDecimal.valueOf(0.8))) < 0) {
            createIfAbsent(employee, "ACTUAL_DAYS_DROP", SEVERITY_HIGH, periodStart, periodEnd,
                    "So ngay cong thuc te giam hon 20% so voi trung binh 3 thang truoc.", created);
        }
    }

    private void createIfAbsent(
            Employee employee,
            String ruleCode,
            String severity,
            LocalDate periodStart,
            LocalDate periodEnd,
            String message,
            List<AttendanceAnomaly> created
    ) {
        if (employee == null || employee.getId() == null) {
            return;
        }
        if (attendanceAnomalyRepository.findByEmployeeIdAndRuleCodeAndPeriodStartAndPeriodEnd(
                employee.getId(), ruleCode, periodStart, periodEnd).isPresent()) {
            return;
        }
        AttendanceAnomaly anomaly = AttendanceAnomaly.builder()
                .employee(employee)
                .ruleCode(ruleCode)
                .severity(severity)
                .periodStart(periodStart)
                .periodEnd(periodEnd)
                .message(message)
                .status(STATUS_OPEN)
                .detectedAt(LocalDateTime.now())
                .build();
        AttendanceAnomaly saved = attendanceAnomalyRepository.save(anomaly);
        created.add(saved);
        notifyManager(employee, saved);
    }

    private void notifyManager(Employee employee, AttendanceAnomaly anomaly) {
        Employee manager = employee.getManager();
        if (manager != null) {
            notificationService.createNotification(
                    manager,
                    "ATTENDANCE_ANOMALY",
                    "Canh bao cham cong",
                    anomaly.getMessage(),
                    "/dashboard"
            );
        }
        List<User> hrUsers = userRepository.findActiveUsersByRoleNames(Set.of(RoleType.SUPER_ADMIN, RoleType.HR_ADMIN, RoleType.HR_STAFF));
        if (hrUsers == null) {
            return;
        }
        hrUsers.stream()
                .map(User::getEmployee)
                .filter(Objects::nonNull)
                .filter(hr -> manager == null || !Objects.equals(hr.getId(), manager.getId()))
                .forEach(hr -> notificationService.createNotification(
                        hr,
                        "ATTENDANCE_ANOMALY",
                        "Canh bao cham cong",
                        anomaly.getMessage(),
                        "/dashboard"
                ));
    }

    private AttendanceAnomalyDto toDto(AttendanceAnomaly anomaly) {
        Employee employee = anomaly.getEmployee();
        return AttendanceAnomalyDto.builder()
                .id(anomaly.getId())
                .employeeId(employee != null ? employee.getId() : null)
                .employeeCode(employee != null ? employee.getEmployeeCode() : null)
                .employeeName(employee != null ? employee.getFullName() : null)
                .ruleCode(anomaly.getRuleCode())
                .severity(anomaly.getSeverity())
                .periodStart(anomaly.getPeriodStart())
                .periodEnd(anomaly.getPeriodEnd())
                .message(anomaly.getMessage())
                .status(anomaly.getStatus())
                .detectedAt(anomaly.getDetectedAt())
                .build();
    }
}
