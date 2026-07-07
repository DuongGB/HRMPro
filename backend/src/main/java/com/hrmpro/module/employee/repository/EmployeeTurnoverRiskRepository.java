package com.hrmpro.module.employee.repository;

import com.hrmpro.module.employee.entity.EmployeeTurnoverRisk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmployeeTurnoverRiskRepository extends JpaRepository<EmployeeTurnoverRisk, Long> {
    List<EmployeeTurnoverRisk> findByPeriodOrderByRiskScoreDesc(String period);
}
