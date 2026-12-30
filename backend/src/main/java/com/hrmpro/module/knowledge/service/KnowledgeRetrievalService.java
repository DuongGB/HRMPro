package com.hrmpro.module.knowledge.service;

import com.hrmpro.module.knowledge.dto.KnowledgeCitationDto;
import com.hrmpro.module.knowledge.entity.KnowledgeChunk;
import com.hrmpro.module.knowledge.entity.KnowledgeDocument;
import com.hrmpro.module.knowledge.repository.KnowledgeChunkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class KnowledgeRetrievalService {

    private static final Set<String> STOP_WORDS = Set.of(
            "la", "co", "cua", "cho", "toi", "the", "nao", "quy", "dinh", "chinh", "sach", "ve", "va", "hoac"
    );

    private final KnowledgeChunkRepository knowledgeChunkRepository;

    public List<KnowledgeCitationDto> retrieveTopCitations(String question, int limit) {
        Set<String> queryTerms = tokenize(question);
        if (queryTerms.isEmpty()) {
            return List.of();
        }

        return knowledgeChunkRepository.findAll().stream()
                .map(chunk -> toScoredCitation(chunk, score(chunk, queryTerms)))
                .filter(citation -> citation.score() > 0)
                .sorted(Comparator.comparingInt(KnowledgeCitationDto::score).reversed())
                .limit(Math.max(1, limit))
                .toList();
    }

    private KnowledgeCitationDto toScoredCitation(KnowledgeChunk chunk, int score) {
        KnowledgeDocument document = chunk.getDocument();
        return new KnowledgeCitationDto(
                chunk.getId(),
                document != null ? document.getTitle() : "",
                document != null ? document.getCategory() : "",
                chunk.getPageNumber(),
                chunk.getSectionTitle(),
                chunk.getChunkContent(),
                score
        );
    }

    private int score(KnowledgeChunk chunk, Set<String> queryTerms) {
        Set<String> contentTerms = tokenize(chunk.getChunkContent() + " " + safe(chunk.getSectionTitle()));
        int score = 0;
        for (String term : queryTerms) {
            if (contentTerms.contains(term)) {
                score++;
            }
        }
        return score;
    }

    private Set<String> tokenize(String text) {
        return Arrays.stream(normalize(text).split("[^a-z0-9]+"))
                .filter(token -> token.length() >= 3)
                .filter(token -> !STOP_WORDS.contains(token))
                .collect(Collectors.toSet());
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return normalized.toLowerCase(Locale.ROOT);
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
