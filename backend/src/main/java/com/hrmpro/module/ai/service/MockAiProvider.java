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
                      "description": "Mo ta cong viec mau tu MockAiProvider cho HRMPro.",
                      "requirements": "Yeu cau mau tu MockAiProvider, co the chinh sua truoc khi dang tin.",
                      "suggestedTags": ["HRMPro", "Tuyen dung", "AI"]
                    }
                    """,
            "SMART_EMAIL", "Email draft mau tu MockAiProvider.",
            "PERFORMANCE_REVIEW", "Nhan xet hieu suat mau tu MockAiProvider.",
            "CHATBOT", "Cau tra loi HR mau tu MockAiProvider."
    );

    public MockAiProvider(AiProperties properties) {
        this.properties = properties;
    }

    @Override
    public AiGenerationResult generate(AiGenerationRequest request) {
        String content = responses.getOrDefault(request.type(), "AI draft mau tu MockAiProvider.");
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
