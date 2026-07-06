CREATE TABLE IF NOT EXISTS ai_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    request_type VARCHAR(100) NOT NULL,
    requester_employee_id BIGINT,
    feature_name VARCHAR(100) NOT NULL,
    provider VARCHAR(50),
    model VARCHAR(100),
    status VARCHAR(30) NOT NULL,
    input_tokens INTEGER,
    output_tokens INTEGER,
    latency_ms BIGINT,
    error_message TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ai_audit_logs_requester_created_at
    ON ai_audit_logs(requester_employee_id, created_at);

CREATE INDEX IF NOT EXISTS idx_ai_audit_logs_feature_created_at
    ON ai_audit_logs(feature_name, created_at);
