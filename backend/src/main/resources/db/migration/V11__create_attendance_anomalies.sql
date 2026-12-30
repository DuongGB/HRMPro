CREATE TABLE attendance_anomalies (
    id BIGSERIAL PRIMARY KEY,
    employee_id BIGINT NOT NULL REFERENCES employees(id),
    rule_code VARCHAR(80) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    message VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    detected_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_attendance_anomaly_rule_period UNIQUE (employee_id, rule_code, period_start, period_end)
);

CREATE INDEX idx_attendance_anomalies_status ON attendance_anomalies(status);
CREATE INDEX idx_attendance_anomalies_employee ON attendance_anomalies(employee_id);
