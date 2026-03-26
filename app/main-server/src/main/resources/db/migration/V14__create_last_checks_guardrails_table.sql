CREATE TABLE IF NOT EXISTS experiment_guardrail_checks
(
    experiment_version_id UUID PRIMARY KEY REFERENCES experiment_versions (id) ON DELETE CASCADE,
    last_check_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);