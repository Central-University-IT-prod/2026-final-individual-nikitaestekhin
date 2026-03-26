CREATE TABLE experiment_versions
(
    id                            UUID PRIMARY KEY     DEFAULT gen_random_uuid(),
    experiment_id                 UUID        NOT NULL REFERENCES experiments (id) ON DELETE CASCADE,
    version_number                INTEGER     NOT NULL,

    -- Status
    status                        VARCHAR(50) NOT NULL CHECK (
        status IN ('DRAFT', 'IN_REVIEW', 'APPROVED', 'RUNNING',
                   'PAUSED', 'COMPLETED', 'ARCHIVED', 'DECLINED')
        ),

    -- Configuration (frozen after review submission)
    audience_percentage           INTEGER     NOT NULL CHECK (audience_percentage BETWEEN 1 AND 100),

    -- Targeting DSL
    targeting_dsl_raw             TEXT,
    targeting_dsl_compiled        TEXT,

    -- Guardrail DSL
    guardrail_dsl_raw             TEXT,
    guardrail_dsl_compiled        TEXT,
    guardrail_check_frequency_sec INTEGER,
    guardrail_window_sec          INTEGER,

    -- Metrics
    metric_ids                    UUID[]      NOT NULL DEFAULT '{}',

    -- Review snapshot
    review_group_id               UUID REFERENCES review_groups (id),
    quorum_size_at_submission     INTEGER,

    -- Lifecycle timestamps
    submitted_for_review_at       TIMESTAMPTZ,
    approved_at                   TIMESTAMPTZ,
    declined_at                   TIMESTAMPTZ,
    started_at                    TIMESTAMPTZ,
    paused_at                     TIMESTAMPTZ,
    completed_at                  TIMESTAMPTZ,
    archived_at                   TIMESTAMPTZ,

    created_at                    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                    TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (experiment_id, version_number)
);
CREATE INDEX idx_exp_ver_exp ON experiment_versions (experiment_id);
CREATE INDEX idx_exp_ver_status ON experiment_versions (status);


CREATE TABLE experiment_variants
(
    id                    UUID PRIMARY KEY      DEFAULT gen_random_uuid(),
    experiment_version_id UUID         NOT NULL REFERENCES experiment_versions (id) ON DELETE CASCADE,
    name                  VARCHAR(255) NOT NULL,
    value                 TEXT         NOT NULL,
    weight                INTEGER      NOT NULL CHECK (weight >= 0),
    UNIQUE (experiment_version_id, name)
);
CREATE INDEX idx_var_version ON experiment_variants (experiment_version_id);


CREATE TABLE experiment_reviews
(
    id                    UUID PRIMARY KEY     DEFAULT gen_random_uuid(),
    experiment_version_id UUID        NOT NULL REFERENCES experiment_versions (id) ON DELETE CASCADE,
    reviewer_id           UUID        NOT NULL,
    decision              VARCHAR(20) NOT NULL CHECK (decision IN ('APPROVE', 'DECLINE', 'REQUEST_CHANGES')),
    comment               TEXT,
    decided_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (experiment_version_id, reviewer_id)
);
CREATE INDEX idx_reviews_version ON experiment_reviews (experiment_version_id);


CREATE TABLE guardrail_triggers
(
    id                    UUID PRIMARY KEY          DEFAULT gen_random_uuid(),
    experiment_version_id UUID             NOT NULL REFERENCES experiment_versions (id) ON DELETE CASCADE,
    metric_id             UUID             NOT NULL,
    threshold_value       DOUBLE PRECISION NOT NULL,
    actual_value          DOUBLE PRECISION NOT NULL,
    window_sec            INTEGER          NOT NULL,
    action_taken          VARCHAR(50)      NOT NULL,
    triggered_at          TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_guardrail_version ON guardrail_triggers (experiment_version_id);