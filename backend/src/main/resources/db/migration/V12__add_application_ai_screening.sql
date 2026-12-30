ALTER TABLE applications
    ADD COLUMN IF NOT EXISTS ai_match_score INTEGER,
    ADD COLUMN IF NOT EXISTS ai_analysis TEXT,
    ADD COLUMN IF NOT EXISTS ai_recommendation VARCHAR(30);

CREATE INDEX IF NOT EXISTS idx_applications_ai_match_score ON applications(ai_match_score);
CREATE INDEX IF NOT EXISTS idx_applications_ai_recommendation ON applications(ai_recommendation);
