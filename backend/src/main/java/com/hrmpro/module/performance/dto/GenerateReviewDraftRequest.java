package com.hrmpro.module.performance.dto;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GenerateReviewDraftRequest {
    private BigDecimal reviewerScore;
    private List<KpiRecordDto> kpis;
}
