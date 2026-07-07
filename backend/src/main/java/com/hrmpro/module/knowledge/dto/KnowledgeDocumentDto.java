package com.hrmpro.module.knowledge.dto;

import java.time.LocalDateTime;

public record KnowledgeDocumentDto(
        Long id,
        String title,
        String category,
        String sourceFileUrl,
        int chunkCount,
        LocalDateTime createdAt
) {
}
