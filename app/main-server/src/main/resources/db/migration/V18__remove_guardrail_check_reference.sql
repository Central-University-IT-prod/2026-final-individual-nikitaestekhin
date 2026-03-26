DROP TABLE IF EXISTS experiment_guardrail_checks CASCADE;

CREATE TABLE experiment_guardrail_checks (
    experiment_version_id UUID NOT NULL,
    last_check_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    
    CONSTRAINT pk_experiment_guardrail_checks PRIMARY KEY (experiment_version_id)
);
