package com.hrmpro.module.ai.service;

import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.config.AiProperties;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.dto.AiGenerationResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

public class SpringAiProvider implements AiProvider {

    private final AiProperties properties;
    private final RestClient restClient;

    public SpringAiProvider(AiProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getTimeoutMs());
        requestFactory.setReadTimeout(properties.getTimeoutMs());
        this.restClient = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .defaultHeader("Authorization", "Bearer " + properties.getApiKey())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public AiGenerationResult generate(AiGenerationRequest request) {
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            throw new AppException("Nhà cung cấp AI chưa được cấu hình", HttpStatus.SERVICE_UNAVAILABLE);
        }

        Map<String, Object> body = Map.of(
                "model", properties.getModel(),
                "messages", List.of(Map.of("role", "user", "content", request.prompt())),
                "temperature", 0.2
        );

        Map<String, Object> response = restClient.post()
                .uri("/chat/completions")
                .body(body)
                .retrieve()
                .body(Map.class);

        List<Map<String, Object>> choices = response == null
                ? List.of()
                : (List<Map<String, Object>>) response.getOrDefault("choices", List.of());
        Map<String, Object> firstChoice = choices.isEmpty() ? Map.of() : choices.get(0);
        Map<String, Object> message = (Map<String, Object>) firstChoice.getOrDefault("message", Map.of());
        Map<String, Object> usage = response == null
                ? Map.of()
                : (Map<String, Object>) response.getOrDefault("usage", Map.of());

        return AiGenerationResult.builder()
                .content(String.valueOf(message.getOrDefault("content", "")))
                .finishReason(String.valueOf(firstChoice.getOrDefault("finish_reason", "UNKNOWN")))
                .inputTokens(toInteger(usage.get("prompt_tokens")))
                .outputTokens(toInteger(usage.get("completion_tokens")))
                .provider(properties.getProvider())
                .model(properties.getModel())
                .build();
    }

    private Integer toInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return null;
    }
}
