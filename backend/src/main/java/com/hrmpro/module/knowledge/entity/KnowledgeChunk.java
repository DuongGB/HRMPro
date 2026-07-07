package com.hrmpro.module.knowledge.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "knowledge_chunks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class KnowledgeChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    private KnowledgeDocument document;

    @Column(name = "chunk_content", columnDefinition = "TEXT", nullable = false)
    private String chunkContent;

    @Column(name = "metadata", columnDefinition = "TEXT")
    private String metadata;

    @Column(name = "embedding_vector", columnDefinition = "TEXT")
    private String embeddingVector;

    @Column(name = "page_number")
    private Integer pageNumber;

    @Column(name = "section_title", length = 200)
    private String sectionTitle;
}
