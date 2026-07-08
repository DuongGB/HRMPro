package com.hrmpro.module.ai.service;

import com.hrmpro.module.ai.config.AiProperties;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;

import java.util.Map;

public class MockAiProvider implements AiProvider {

    private final AiProperties properties;
    private final Map<String, String> responses = Map.of(
            "JD_GENERATOR", """
                    {
                      "description": "Mô tả công việc mẫu từ MockAiProvider cho HRMPro.",
                      "requirements": "Yêu cầu mẫu từ MockAiProvider, có thể chỉnh sửa trước khi đăng tin.",
                      "suggestedTags": ["HRMPro", "Tuyển dụng", "AI"]
                    }
                    """,
            "SMART_EMAIL", """
                    {
                      "subject": "[HRMPro] Email nháp mẫu từ MockAiProvider",
                      "body": "Email nháp mẫu từ MockAiProvider, vui lòng xem lại trước khi gửi."
                    }
                    """,
            "PERFORMANCE_REVIEW", """
                    {
                      "reviewerCommentDraft": "Nhận xét hiệu suất mẫu từ MockAiProvider, quản lý cần xem lại trước khi lưu.",
                      "goalsNextDraft": "Mục tiêu kỳ tới mẫu từ MockAiProvider.",
                      "riskNotes": "Ghi chú rủi ro mẫu từ MockAiProvider."
                    }
                    """,
            "CHATBOT", "Câu trả lời HR mẫu từ MockAiProvider.",
            "DASHBOARD_INSIGHTS", """
                    {
                      "summary": "Tóm tắt dashboard từ MockAiProvider.",
                      "recommendations": ["Theo dõi biến động tuyển dụng", "Kiểm tra dữ liệu chấm công"],
                      "riskHighlights": ["Chi phí lương cần được theo dõi"],
                      "generatedBy": "mock"
                    }
                    """,
            "RESUME_SCREENING", """
                    {
                      "score": 82,
                      "recommendation": "STRONG_MATCH",
                      "skills": ["Java", "Spring Boot", "PostgreSQL"],
                      "summary": "Ứng viên có kỹ năng phù hợp với JD mẫu."
                    }
                    """
    );

    public MockAiProvider(AiProperties properties) {
        this.properties = properties;
    }

    @Override
    public AiGenerationResult generate(AiGenerationRequest request) {
        String content = responses.getOrDefault(request.type(), "Bản nháp AI mẫu từ MockAiProvider.");
        int inputTokens = Math.max(1, safePrompt(request).length() / 4);
        int outputTokens = Math.max(1, content.length() / 4);
        return AiGenerationResult.builder()
                .content(content)
                .finishReason("STOP")
                .inputTokens(inputTokens)
                .outputTokens(outputTokens)
                .provider("mock")
                .model(properties.getModel())
                .build();
    }

    private String safePrompt(AiGenerationRequest request) {
        return request.prompt() == null ? "" : request.prompt();
    }
}
