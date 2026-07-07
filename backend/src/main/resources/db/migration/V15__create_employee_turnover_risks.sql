CREATE TABLE employee_turnover_risks (
    id BIGSERIAL PRIMARY KEY,
    employee_id BIGINT NOT NULL REFERENCES employees(id),
    risk_score INTEGER NOT NULL,
    risk_level VARCHAR(20) NOT NULL,
    top_factors TEXT,
    period VARCHAR(20) NOT NULL,
    generated_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_employee_turnover_risk_period UNIQUE (employee_id, period)
);

CREATE INDEX idx_employee_turnover_risks_period_score ON employee_turnover_risks(period, risk_score DESC);
CREATE INDEX idx_employee_turnover_risks_employee ON employee_turnover_risks(employee_id);
