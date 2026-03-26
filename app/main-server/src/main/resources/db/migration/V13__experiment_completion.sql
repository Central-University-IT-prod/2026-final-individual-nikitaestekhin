CREATE TABLE experiment_version_metric_results
(
    id                    UUID PRIMARY KEY          DEFAULT gen_random_uuid(),
    experiment_version_id UUID             NOT NULL REFERENCES experiment_versions (id) ON DELETE CASCADE,
    metric_id             UUID             NOT NULL,
    metric_name           VARCHAR(255)     NOT NULL,
    variant_id            UUID             NOT NULL,
    variant_name          VARCHAR(255)     NOT NULL,
    metric_value          DOUBLE PRECISION NOT NULL,
    calculated_at         TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    error_message         TEXT,
    CONSTRAINT uk_version_metric_variant UNIQUE (experiment_version_id, metric_id, variant_id)
);

ALTER TABLE experiment_versions
    ADD COLUMN completion_decision     VARCHAR(50),
    ADD COLUMN winner_variant_id       UUID,
    ADD COLUMN completion_comment      TEXT,
    ADD COLUMN metrics_calculated_at   TIMESTAMPTZ,
    ADD COLUMN feature_flag_updated_at TIMESTAMPTZ;