package com.hrmpro.module.ai.config;

import com.hrmpro.module.ai.service.AiProvider;
import com.hrmpro.module.ai.service.MockAiProvider;
import com.hrmpro.module.ai.service.SpringAiProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    public static final String AI_CACHE_PREFIX = "ai:";

    @Bean
    @Primary
    public AiProvider aiProvider(AiProperties properties) {
        if ("mock".equalsIgnoreCase(properties.getProvider())) {
            return new MockAiProvider(properties);
        }
        return new SpringAiProvider(properties);
    }

    @Bean("fallbackAiProvider")
    public AiProvider fallbackAiProvider(AiProperties properties) {
        return new MockAiProvider(properties);
    }

    @Bean
    public Duration aiCacheTtl(AiProperties properties) {
        return Duration.ofSeconds(properties.getCacheTtlSeconds());
    }

}
