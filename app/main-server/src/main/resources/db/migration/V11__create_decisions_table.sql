CREATE TABLE experiment_decisions
(
    decision_id   UUID PRIMARY KEY,
    subject_id    VARCHAR(255) NOT NULL,
    feature_key   VARCHAR(255) NOT NULL,
    experiment_id UUID,
    variant_id    UUID,
    variant_name  VARCHAR(255),
    value         TEXT         NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_decisions_subject ON experiment_decisions (subject_id);
CREATE INDEX idx_decisions_feature ON experiment_decisions (feature_key);
CREATE INDEX idx_decisions_experiment ON experiment_decisions (experiment_id);

CREATE UNIQUE INDEX idx_decisions_unique ON experiment_decisions (decision_id);