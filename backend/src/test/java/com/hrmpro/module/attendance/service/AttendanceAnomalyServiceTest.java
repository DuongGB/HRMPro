package com.hrmpro.module.attendance.service;

import com.hrmpro.module.auth.repository.UserRepository;
import com.hrmpro.module.attendance.entity.AttendanceAnomaly;
import com.hrmpro.module.attendance.entity.AttendanceLog;
import com.hrmpro.module.attendance.entity.AttendanceSummary;
import com.hrmpro.module.attendance.repository.AttendanceAnomalyRepository;
import com.hrmpro.module.attendance.repository.AttendanceLogRepository;
import com.hrmpro.module.attendance.repository.AttendanceSummaryRepository;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import com.hrmpro.module.employee.service.NotificationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("AttendanceAnomalyService Unit Tests")
class AttendanceAnomalyServiceTest {

    @Test
    @DisplayName("detectDailyAnomalies persists explainable attendance rules and notifies manager")
    void detectDailyAnomalies_PersistsRulesAndNotifiesManager() {
        Employee manager = Employee.builder().id(2L).firstName("Manager").lastName("Nguyen").build();
        Employee employee = Employee.builder().id(1L).employeeCode("EMP001").firstName("An").lastName("Tran").manager(manager).build();
        AttendanceSummaryRepository summaryRepository = mock(AttendanceSummaryRepository.class);
        AttendanceLogRepository logRepository = mock(AttendanceLogRepository.class);
        AttendanceAnomalyRepository anomalyRepository = mock(AttendanceAnomalyRepository.class);
        EmployeeRepository employeeRepository = mock(EmployeeRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        NotificationService notificationService = mock(NotificationService.class);
        AttendanceAnomalyService service = new AttendanceAnomalyService(
                summaryRepository,
                logRepository,
                anomalyRepository,
                employeeRepository,
                userRepository,
                notificationService
        );
        LocalDate periodStart = LocalDate.now().withDayOfMonth(1);
        LocalDate periodEnd = LocalDate.now();
        AttendanceSummary current = AttendanceSummary.builder()
                .employee(employee)
                .year(periodStart.getYear())
                .month(periodStart.getMonthValue())
                .lateCount(5)
                .actualDays(BigDecimal.valueOf(10))
                .overtimeHours(BigDecimal.ZERO)
                .build();
        AttendanceSummary prev1 = AttendanceSummary.builder().employee(employee).actualDays(BigDecimal.valueOf(18)).build();
        AttendanceSummary prev2 = AttendanceSummary.builder().employee(employee).actualDays(BigDecimal.valueOf(20)).build();
        AttendanceSummary prev3 = AttendanceSummary.builder().employee(employee).actualDays(BigDecimal.valueOf(22)).build();

        when(summaryRepository.findAll()).thenReturn(List.of(current, prev1, prev2, prev3));
        when(logRepository.findByEmployeeIdAndWorkDateBetween(eq(1L), eq(periodStart), eq(periodEnd)))
                .thenReturn(List.of(
                        log(employee, periodStart.with(java.time.DayOfWeek.MONDAY), "ABSENT", null, null),
                        log(employee, periodStart.with(java.time.DayOfWeek.FRIDAY), "ABSENT", null, null),
                        log(employee, periodStart.with(java.time.DayOfWeek.MONDAY).plusWeeks(1), "ABSENT", null, null),
                        log(employee, periodStart.plusDays(10), "ON_TIME", "09:00", "10:30"),
                        log(employee, periodStart.plusDays(1), "ON_TIME", "08:00", "18:30"),
                        log(employee, periodStart.plusDays(2), "ON_TIME", "08:00", "18:30"),
                        log(employee, periodStart.plusDays(3), "ON_TIME", "08:00", "18:30"),
                        log(employee, periodStart.plusDays(4), "ON_TIME", "08:00", "18:30"),
                        log(employee, periodStart.plusDays(8), "ON_TIME", "08:00", "18:30"),
                        log(employee, periodStart.plusDays(9), "ON_TIME", "08:00", "18:30"),
                        log(employee, periodStart.plusDays(11), "ON_TIME", "08:00", "18:30"),
                        log(employee, periodStart.plusDays(12), "ON_TIME", "08:00", "18:30")
                ));
        when(anomalyRepository.findByEmployeeIdAndRuleCodeAndPeriodStartAndPeriodEnd(eq(1L), any(), eq(periodStart), eq(periodEnd)))
                .thenReturn(Optional.empty());
        when(anomalyRepository.save(any(AttendanceAnomaly.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<AttendanceAnomaly> anomalies = service.detectDailyAnomalies();

        assertThat(anomalies).extracting(AttendanceAnomaly::getRuleCode)
                .contains("MONTHLY_LATE_COUNT", "MONDAY_FRIDAY_ABSENCE_PATTERN", "GHOST_ATTENDANCE", "WEEKLY_OVERTIME", "ACTUAL_DAYS_DROP");
        assertThat(anomalies).allSatisfy(anomaly -> {
            assertThat(anomaly.getEmployee()).isEqualTo(employee);
            assertThat(anomaly.getStatus()).isEqualTo("OPEN");
            assertThat(anomaly.getDetectedAt()).isNotNull();
        });
        verify(notificationService, atLeastOnce()).createNotification(eq(manager), eq("ATTENDANCE_ANOMALY"), any(), any(), eq("/dashboard"));
    }

    private AttendanceLog log(Employee employee, LocalDate date, String status, String checkIn, String checkOut) {
        return AttendanceLog.builder()
                .employee(employee)
                .workDate(date)
                .status(status)
                .checkIn(checkIn == null ? null : LocalDateTime.parse(date + "T" + checkIn + ":00"))
                .checkOut(checkOut == null ? null : LocalDateTime.parse(date + "T" + checkOut + ":00"))
                .build();
    }
}
