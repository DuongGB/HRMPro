CREATE TABLE payroll_anomalies (
    id BIGSERIAL PRIMARY KEY,
    payroll_run_id BIGINT NOT NULL REFERENCES payroll_runs(id) ON DELETE CASCADE,
    employee_id BIGINT REFERENCES employees(id) ON DELETE SET NULL,
    rule_code VARCHAR(80) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    message TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    detected_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_payroll_anomalies_run ON payroll_anomalies(payroll_run_id);
CREATE INDEX idx_payroll_anomalies_employee ON payroll_anomalies(employee_id);
CREATE INDEX idx_payroll_anomalies_severity_status ON payroll_anomalies(severity, status);
