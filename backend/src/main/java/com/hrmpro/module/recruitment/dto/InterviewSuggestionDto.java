package com.hrmpro.module.recruitment.dto;

import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InterviewSuggestionDto {
    private LocalDateTime scheduledAt;
    private Integer durationMinutes;
    private Long interviewerId;
    private String interviewerName;
    private Integer score;
    private String reason;
}
