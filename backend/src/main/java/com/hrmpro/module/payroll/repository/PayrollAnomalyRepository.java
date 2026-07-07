package com.hrmpro.module.payroll.repository;

import com.hrmpro.module.payroll.entity.PayrollAnomaly;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PayrollAnomalyRepository extends JpaRepository<PayrollAnomaly, Long> {
    List<PayrollAnomaly> findByPayrollRunIdOrderBySeverityAscDetectedAtDesc(Long payrollRunId);

    void deleteByPayrollRunId(Long payrollRunId);
}
