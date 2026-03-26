CREATE TABLE features
(
    id                    UUID PRIMARY KEY       DEFAULT gen_random_uuid(),
    feature_key           VARCHAR(256)  NOT NULL UNIQUE,
    feature_type          VARCHAR(16)   NOT NULL CHECK (feature_type IN ('STRING', 'NUMBER', 'BOOLEAN', 'ENUM')),
    default_value         VARCHAR(1024) NOT NULL,
    feature_type_metadata VARCHAR(2048)          DEFAULT NULL,
    description           VARCHAR(1024),
    is_active             BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE TABLE feature_tags
(
    id          UUID PRIMARY KEY     DEFAULT gen_random_uuid(),
    tag_name    VARCHAR(64) NOT NULL UNIQUE,
    description VARCHAR(1024),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE feature_flag_tags
(
    flag_id UUID NOT NULL REFERENCES features (id) ON DELETE CASCADE,
    tag_id  UUID NOT NULL REFERENCES feature_tags (id) ON DELETE CASCADE,
    PRIMARY KEY (flag_id, tag_id)
);

CREATE INDEX idx_feature_flags_key ON features (feature_key);
CREATE INDEX idx_feature_flags_active ON features (is_active);
CREATE INDEX idx_feature_tags_name ON feature_tags (tag_name);
CREATE INDEX idx_feature_flag_tags_flag ON feature_flag_tags (flag_id);
CREATE INDEX idx_feature_flag_tags_tag ON feature_flag_tags (tag_id);