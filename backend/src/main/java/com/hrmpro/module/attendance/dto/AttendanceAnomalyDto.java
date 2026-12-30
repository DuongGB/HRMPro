package com.hrmpro.module.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceAnomalyDto {

    private Long id;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private String ruleCode;
    private String severity;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private String message;
    private String status;
    private LocalDateTime detectedAt;
}
