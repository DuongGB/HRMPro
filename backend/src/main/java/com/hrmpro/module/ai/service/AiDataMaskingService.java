package com.hrmpro.module.ai.service;

import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

@Service
public class AiDataMaskingService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MONEY_PATTERN = Pattern.compile(
            "\\b\\d{1,3}(?:[,.]\\d{3})+(?:\\s?(?:VND|VNĐ|đ|dong))?\\b|\\b\\d+(?:\\.\\d+)?\\s?(?:VND|VNĐ|đ|dong)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "(?<!\\w)(?:\\+?\\d[\\d\\s().-]{7,}\\d)(?!\\w)"
    );
    private static final Pattern NAME_LABEL_PATTERN = Pattern.compile(
            "(?im)\\b((?:employee|candidate|nhan vien|ung vien)\\s+name\\s*:\\s*|(?:ten nhan vien|ten ung vien)\\s*:\\s*)([^\\r\\n,;]+)"
    );

    public String maskSensitiveText(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }

        String masked = MONEY_PATTERN.matcher(text).replaceAll("[MONEY]");
        masked = EMAIL_PATTERN.matcher(masked).replaceAll("[EMAIL]");
        masked = NAME_LABEL_PATTERN.matcher(masked).replaceAll("$1[NAME]");
        masked = PHONE_PATTERN.matcher(masked).replaceAll("[PHONE]");
        return masked;
    }

    public String maskChatContent(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        return "[CHAT_CONTENT_MASKED]";
    }
}
