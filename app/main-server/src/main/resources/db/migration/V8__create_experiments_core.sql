CREATE TABLE experiments
(
    id                 UUID PRIMARY KEY      DEFAULT gen_random_uuid(),
    feature_key        VARCHAR(255) NOT NULL,
    name               VARCHAR(255) NOT NULL,
    owner_id           UUID         NOT NULL,
    current_version_id UUID,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_exp_feature_key ON experiments (feature_key);
CREATE INDEX idx_exp_owner ON experiments (owner_id);