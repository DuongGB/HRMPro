package com.hrmpro.module.attendance.repository;

import com.hrmpro.module.attendance.entity.AttendanceAnomaly;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceAnomalyRepository extends JpaRepository<AttendanceAnomaly, Long> {

    Optional<AttendanceAnomaly> findByEmployeeIdAndRuleCodeAndPeriodStartAndPeriodEnd(
            Long employeeId,
            String ruleCode,
            LocalDate periodStart,
            LocalDate periodEnd
    );

    @Query("SELECT a FROM AttendanceAnomaly a WHERE a.status = 'OPEN' " +
            "AND (:managerId IS NULL OR a.employee.manager.id = :managerId) " +
            "ORDER BY a.detectedAt DESC")
    List<AttendanceAnomaly> findOpenAnomalies(@Param("managerId") Long managerId);
}
