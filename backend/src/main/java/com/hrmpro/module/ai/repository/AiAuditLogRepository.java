package com.hrmpro.module.ai.repository;

import com.hrmpro.module.ai.entity.AiAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

public interface AiAuditLogRepository extends JpaRepository<AiAuditLog, Long> {

    long countByRequesterEmployeeIdAndCreatedAtAfter(Long requesterEmployeeId, LocalDateTime createdAt);
}
