package com.hrmpro.module.payroll.dto;

import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PayrollAnomalyDto {
    private Long id;
    private Long payrollRunId;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private String ruleCode;
    private String severity;
    private String message;
    private String status;
    private LocalDateTime detectedAt;
}
