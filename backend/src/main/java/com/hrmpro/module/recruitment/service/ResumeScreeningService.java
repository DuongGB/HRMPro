package com.hrmpro.module.recruitment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrmpro.common.exception.AppException;
import com.hrmpro.common.service.MinioService;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import com.hrmpro.module.ai.service.AiDataMaskingService;
import com.hrmpro.module.ai.service.AiPromptService;
import com.hrmpro.module.recruitment.entity.Application;
import com.hrmpro.module.recruitment.entity.JobPosting;
import com.hrmpro.module.recruitment.repository.ApplicationRepository;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ResumeScreeningService {

    private static final String REQUEST_TYPE = "RESUME_SCREENING";
    private static final String FEATURE_NAME = "resume-screening";
    private static final Set<String> ALLOWED_ROLES = Set.of("RECRUITER");
    private static final Set<String> RECOMMENDATIONS = Set.of("STRONG_MATCH", "POTENTIAL", "WEAK_MATCH");

    private final ApplicationRepository applicationRepository;
    private final MinioService minioService;
    private final AiPromptService aiPromptService;
    private final AiDataMaskingService maskingService;
    private final ObjectMapper objectMapper;

    @Value("${app.minio.bucket.documents:hrmpro-documents}")
    private String documentsBucket;

    @Transactional
    public Application screenApplication(Long applicationId, Long requesterEmployeeId, String requesterRole) {
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new AppException("Không tìm thấy hồ sơ ứng viên ID: " + applicationId, HttpStatus.NOT_FOUND));

        String cvText = extractCvText(application.getCvUrl());
        String prompt = maskingService.maskSensitiveText(buildPrompt(application, cvText));
        AiGenerationRequest aiRequest = AiGenerationRequest.builder()
                .type(REQUEST_TYPE)
                .featureName(FEATURE_NAME)
                .prompt(prompt)
                .requesterEmployeeId(requesterEmployeeId)
                .requesterRole(requesterRole)
                .allowedRoles(ALLOWED_ROLES)
                .metadata(Map.of("applicationId", applicationId))
                .build();

        try {
            AiGenerationResult result = aiPromptService.generate(aiRequest);
            JsonNode analysis = parseAnalysis(result.content());
            application.setAiMatchScore(clampScore(analysis.path("score").asInt()));
            application.setAiRecommendation(resolveRecommendation(analysis.path("recommendation").asText()));
            application.setAiAnalysis(objectMapper.writeValueAsString(analysis));
            return applicationRepository.save(application);
        } catch (AppException ex) {
            throw ex;
        } catch (RuntimeException | JsonProcessingException ex) {
            throw new AppException("Không thể sàng lọc CV bằng AI", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private String extractCvText(String cvUrl) {
        if (isBlank(cvUrl)) {
            throw new AppException("Ứng viên chưa có CV để sàng lọc", HttpStatus.BAD_REQUEST);
        }
        StorageLocation location = resolveStorageLocation(cvUrl.trim());
        try (InputStream inputStream = minioService.getObjectStream(location.bucket(), location.objectName())) {
            byte[] bytes = inputStream.readAllBytes();
            String pdfText = parsePdf(bytes);
            if (!isBlank(pdfText)) {
                return pdfText;
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new AppException("Không thể đọc nội dung CV", HttpStatus.BAD_REQUEST);
        }
    }

    private String parsePdf(byte[] bytes) {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(bytes))) {
            return new PDFTextStripper().getText(document);
        } catch (IOException ex) {
            return "";
        }
    }

    private StorageLocation resolveStorageLocation(String cvUrl) {
        String normalized = cvUrl
                .replace("\\", "/")
                .replaceFirst("^https?://[^/]+/", "")
                .replaceFirst("^/+", "");
        int separator = normalized.indexOf('/');
        if (separator > 0) {
            return new StorageLocation(normalized.substring(0, separator), normalized.substring(separator + 1));
        }
        return new StorageLocation(documentsBucket, normalized);
    }

    private String buildPrompt(Application application, String cvText) {
        JobPosting job = application.getJobPosting();
        return """
                Bạn là chuyên gia tuyển dụng HRMPro. Hãy chấm điểm CV theo JD.
                Chỉ trả về JSON hợp lệ với key: score, recommendation, skills, summary.
                recommendation chỉ được là STRONG_MATCH, POTENTIAL hoặc WEAK_MATCH.

                Thông tin ứng viên:
                Tên ứng viên: %s
                Email ứng viên: %s
                Số điện thoại ứng viên: %s

                Tin tuyen dung:
                Tiêu đề: %s
                Yêu cầu: %s

                Nội dung CV:
                %s
                """.formatted(
                safeValue(application.getCandidateName()),
                safeValue(application.getCandidateEmail()),
                safeValue(application.getCandidatePhone()),
                job != null ? safeValue(job.getTitle()) : "",
                job != null ? safeValue(job.getRequirements()) : "",
                safeValue(cvText)
        );
    }

    private JsonNode parseAnalysis(String content) {
        try {
            JsonNode node = objectMapper.readTree(extractJsonObject(content));
            if (!node.has("score") || !node.has("recommendation")) {
                throw new AppException("AI trả về phân tích CV không đúng định dạng", HttpStatus.BAD_GATEWAY);
            }
            return node;
        } catch (JsonProcessingException ex) {
            throw new AppException("AI trả về phân tích CV không đúng định dạng", HttpStatus.BAD_GATEWAY);
        }
    }

    private String extractJsonObject(String content) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        int firstBrace = trimmed.indexOf('{');
        int lastBrace = trimmed.lastIndexOf('}');
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return trimmed.substring(firstBrace, lastBrace + 1);
        }
        return trimmed;
    }

    private int clampScore(int score) {
        return Math.max(0, Math.min(100, score));
    }

    private String resolveRecommendation(String recommendation) {
        if (RECOMMENDATIONS.contains(recommendation)) {
            return recommendation;
        }
        return "POTENTIAL";
    }

    private String safeValue(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private record StorageLocation(String bucket, String objectName) {
    }
}
