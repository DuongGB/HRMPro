package com.hrmpro.module.ai.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AiDataMaskingService Unit Tests")
class AiDataMaskingServiceTest {

    private final AiDataMaskingService maskingService = new AiDataMaskingService();

    @Test
    @DisplayName("maskSensitiveText masks names, emails, phones, and salary amounts")
    void maskSensitiveText_MasksSensitiveFields() {
        String raw = """
                Employee name: John Doe
                Candidate name: Jane Smith
                Email: jane.smith@example.com
                Phone: +84 912 345 678
                Salary: 35,000,000 VND
                """;

        String masked = maskingService.maskSensitiveText(raw);

        assertThat(masked).contains("[NAME]", "[EMAIL]", "[PHONE]", "[MONEY]");
        assertThat(masked)
                .doesNotContain("John Doe")
                .doesNotContain("Jane Smith")
                .doesNotContain("jane.smith@example.com")
                .doesNotContain("+84 912 345 678")
                .doesNotContain("35,000,000");
    }

    @Test
    @DisplayName("maskChatContent replaces free-text chat content")
    void maskChatContent_ReplacesFreeText() {
        String masked = maskingService.maskChatContent("I need help with my personal payroll issue.");

        assertThat(masked).isEqualTo("[CHAT_CONTENT_MASKED]");
    }
}
