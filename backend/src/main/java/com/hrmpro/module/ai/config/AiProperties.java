package com.hrmpro.module.ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    private boolean enabled = false;
    private String provider = "mock";
    private String model = "mock-model";
    private String embeddingModel = "mock-embedding";
    private int timeoutMs = 10_000;
    private int cacheTtlSeconds = 3_600;
    private int maxInputChars = 8_000;
    private int dailyUserLimit = 50;
    private int monthlyTenantLimit = 5_000;
    private String baseUrl = "https://api.openai.com/v1";
    private String apiKey = "";
    private Map<String, Boolean> features = new HashMap<>();
}
