package com.hrmpro.module.knowledge.service;

import com.hrmpro.common.exception.AppException;
import com.hrmpro.common.service.MinioService;
import com.hrmpro.module.knowledge.dto.KnowledgeDocumentDto;
import com.hrmpro.module.knowledge.entity.KnowledgeChunk;
import com.hrmpro.module.knowledge.entity.KnowledgeDocument;
import com.hrmpro.module.knowledge.repository.KnowledgeChunkRepository;
import com.hrmpro.module.knowledge.repository.KnowledgeDocumentRepository;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class KnowledgeDocumentService {

    private static final int CHUNK_SIZE = 1200;

    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeChunkRepository chunkRepository;
    private final MinioService minioService;

    @Value("${app.minio.bucket.documents:hrmpro-documents}")
    private String documentsBucket;

    @Transactional
    public KnowledgeDocumentDto uploadDocument(String title, String category, MultipartFile file, Long uploaderEmployeeId) {
        if (file == null || file.isEmpty()) {
            throw new AppException("Tài liệu knowledge base không được để trống", HttpStatus.BAD_REQUEST);
        }
        String safeTitle = isBlank(title) ? file.getOriginalFilename() : title.trim();
        String safeCategory = isBlank(category) ? "POLICY" : category.trim().toUpperCase();
        String objectName = "knowledge/" + UUID.randomUUID() + "_" + safeFilename(file.getOriginalFilename());

        try {
            byte[] bytes = file.getBytes();
            minioService.uploadFile(documentsBucket, objectName, new ByteArrayInputStream(bytes), file.getContentType());
            KnowledgeDocument document = documentRepository.save(KnowledgeDocument.builder()
                    .title(safeTitle)
                    .category(safeCategory)
                    .sourceFileUrl(objectName)
                    .uploadedByEmployeeId(uploaderEmployeeId)
                    .build());
            List<KnowledgeChunk> chunks = buildChunks(document, extractText(bytes));
            chunkRepository.saveAll(chunks);
            return toDto(document, chunks.size());
        } catch (IOException ex) {
            throw new AppException("Không thể đọc tài liệu knowledge base", HttpStatus.BAD_REQUEST);
        }
    }

    @Transactional(readOnly = true)
    public List<KnowledgeDocumentDto> listDocuments() {
        return documentRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(document -> toDto(document, chunkRepository.findByDocumentId(document.getId()).size()))
                .toList();
    }

    private List<KnowledgeChunk> buildChunks(KnowledgeDocument document, String text) {
        String normalized = isBlank(text) ? "" : text.trim();
        if (normalized.isEmpty()) {
            return List.of(KnowledgeChunk.builder()
                    .document(document)
                    .chunkContent("No extractable text")
                    .pageNumber(1)
                    .sectionTitle(document.getTitle())
                    .embeddingVector("[]")
                    .metadata("{\"source\":\"upload\"}")
                    .build());
        }
        java.util.ArrayList<KnowledgeChunk> chunks = new java.util.ArrayList<>();
        for (int start = 0; start < normalized.length(); start += CHUNK_SIZE) {
            int end = Math.min(normalized.length(), start + CHUNK_SIZE);
            String content = normalized.substring(start, end);
            chunks.add(KnowledgeChunk.builder()
                    .document(document)
                    .chunkContent(content)
                    .pageNumber(1 + start / CHUNK_SIZE)
                    .sectionTitle(document.getTitle())
                    .embeddingVector(keywordVector(content))
                    .metadata("{\"source\":\"upload\"}")
                    .build());
        }
        return chunks;
    }

    private String extractText(byte[] bytes) {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(bytes))) {
            return new PDFTextStripper().getText(document);
        } catch (IOException ex) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private String keywordVector(String content) {
        return "\"" + content.replace("\"", "").substring(0, Math.min(200, content.length())) + "\"";
    }

    private KnowledgeDocumentDto toDto(KnowledgeDocument document, int chunkCount) {
        return new KnowledgeDocumentDto(
                document.getId(),
                document.getTitle(),
                document.getCategory(),
                document.getSourceFileUrl(),
                chunkCount,
                document.getCreatedAt()
        );
    }

    private String safeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "document.txt";
        }
        return filename.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
