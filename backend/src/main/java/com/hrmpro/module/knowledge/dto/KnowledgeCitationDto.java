package com.hrmpro.module.knowledge.dto;

public record KnowledgeCitationDto(
        Long chunkId,
        String documentTitle,
        String category,
        Integer pageNumber,
        String sectionTitle,
        String content,
        int score
) {
}
