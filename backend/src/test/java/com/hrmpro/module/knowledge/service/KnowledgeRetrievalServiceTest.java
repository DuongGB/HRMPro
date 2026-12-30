package com.hrmpro.module.knowledge.service;

import com.hrmpro.module.knowledge.dto.KnowledgeCitationDto;
import com.hrmpro.module.knowledge.entity.KnowledgeChunk;
import com.hrmpro.module.knowledge.entity.KnowledgeDocument;
import com.hrmpro.module.knowledge.repository.KnowledgeChunkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("KnowledgeRetrievalService Unit Tests")
class KnowledgeRetrievalServiceTest {

    @Mock private KnowledgeChunkRepository knowledgeChunkRepository;

    private KnowledgeRetrievalService retrievalService;

    @BeforeEach
    void setUp() {
        retrievalService = new KnowledgeRetrievalService(knowledgeChunkRepository);
    }

    @Test
    @DisplayName("retrieveTopCitations returns ranked policy chunks with document title and page metadata")
    void retrieveTopCitations_ReturnsRankedCitations() {
        KnowledgeDocument handbook = KnowledgeDocument.builder()
                .id(1L)
                .title("HR Handbook 2026")
                .category("POLICY")
                .build();
        KnowledgeChunk leavePolicy = KnowledgeChunk.builder()
                .id(10L)
                .document(handbook)
                .chunkContent("Chinh sach nghi phep nam cho nhan vien toan thoi gian la 12 ngay moi nam.")
                .pageNumber(4)
                .sectionTitle("Nghi phep nam")
                .build();
        KnowledgeChunk payrollPolicy = KnowledgeChunk.builder()
                .id(11L)
                .document(handbook)
                .chunkContent("Luong duoc thanh toan vao ngay lam viec cuoi cung hang thang.")
                .pageNumber(8)
                .sectionTitle("Luong")
                .build();

        when(knowledgeChunkRepository.findAll()).thenReturn(List.of(payrollPolicy, leavePolicy));

        List<KnowledgeCitationDto> citations = retrievalService.retrieveTopCitations("quy dinh nghi phep nam", 2);

        assertThat(citations).hasSize(1);
        KnowledgeCitationDto citation = citations.get(0);
        assertThat(citation.documentTitle()).isEqualTo("HR Handbook 2026");
        assertThat(citation.pageNumber()).isEqualTo(4);
        assertThat(citation.sectionTitle()).isEqualTo("Nghi phep nam");
        assertThat(citation.content()).contains("12 ngay");
    }
}
