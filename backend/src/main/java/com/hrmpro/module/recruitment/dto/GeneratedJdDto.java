package com.hrmpro.module.recruitment.dto;

import java.util.List;

public record GeneratedJdDto(
        String description,
        String requirements,
        List<String> suggestedTags
) {
    public GeneratedJdDto {
        suggestedTags = suggestedTags == null ? List.of() : List.copyOf(suggestedTags);
    }
}
