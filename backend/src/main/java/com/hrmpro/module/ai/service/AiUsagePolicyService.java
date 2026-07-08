package com.hrmpro.module.ai.service;

import com.hrmpro.common.exception.AppException;
import com.hrmpro.module.ai.config.AiProperties;
import com.hrmpro.module.ai.dto.AiGenerationRequest;
import com.hrmpro.module.ai.repository.AiAuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AiUsagePolicyService {

    private final AiProperties properties;
    private final AiAuditLogRepository auditLogRepository;

    public void validate(AiGenerationRequest request) {
        if (!properties.isEnabled()) {
            throw new AppException("AI đang tắt", HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (!properties.getFeatures().getOrDefault(request.featureName(), false)) {
            throw new AppException("Tính năng AI đang tắt: " + request.featureName(), HttpStatus.FORBIDDEN);
        }
        validateRole(request.requesterRole(), request.allowedRoles());
        validatePromptSize(request.prompt());
        validateDailyQuota(request.requesterEmployeeId());
    }

    private void validateRole(String requesterRole, Set<String> allowedRoles) {
        if (allowedRoles == null || allowedRoles.isEmpty()) {
            return;
        }
        if (requesterRole == null || !allowedRoles.contains(requesterRole)) {
            throw new AppException("Vai trò người dùng không được phép sử dụng AI", HttpStatus.FORBIDDEN);
        }
    }

    private void validatePromptSize(String prompt) {
        if (prompt != null && prompt.length() > properties.getMaxInputChars()) {
            throw new AppException("Nội dung yêu cầu AI quá dài", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateDailyQuota(Long requesterEmployeeId) {
        if (requesterEmployeeId == null || properties.getDailyUserLimit() <= 0) {
            return;
        }
        long count = auditLogRepository.countByRequesterEmployeeIdAndCreatedAtAfter(
                requesterEmployeeId,
                LocalDate.now().atStartOfDay()
        );
        if (count >= properties.getDailyUserLimit()) {
            throw new AppException("Đã vượt hạn mức AI trong ngày", HttpStatus.TOO_MANY_REQUESTS);
        }
    }
}
