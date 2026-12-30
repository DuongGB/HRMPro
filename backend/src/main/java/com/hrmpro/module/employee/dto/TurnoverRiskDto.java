package com.hrmpro.module.employee.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

public class TurnoverRiskDto {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Readiness {
        private int historicalMonths;
        private long activeEmployees;
        private long terminatedEmployees;
        private boolean predictiveEnabled;
        private List<String> missingSignals;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RiskItem {
        private Long employeeId;
        private String employeeCode;
        private String employeeName;
        private Long managerId;
        private String departmentName;
        private Integer riskScore;
        private String riskLevel;
        private List<String> topFactors;
        private String period;
        private LocalDateTime generatedAt;
    }
}
