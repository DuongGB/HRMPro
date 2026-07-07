package com.hrmpro.module.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiInsightDto {

    private String summary;
    private List<String> recommendations;
    private List<String> riskHighlights;
    private String generatedBy;
}
