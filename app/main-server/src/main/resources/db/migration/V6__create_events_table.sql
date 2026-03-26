CREATE TABLE event_types
(
    id                UUID PRIMARY KEY      DEFAULT gen_random_uuid(),
    event_key         VARCHAR(255) NOT NULL UNIQUE,
    name              VARCHAR(255) NOT NULL,
    description       TEXT,
    validation_schema JSONB        NOT NULL,
    is_active         BOOLEAN      NOT NULL DEFAULT true,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_event_types_event_key ON event_types (event_key);
CREATE INDEX idx_event_types_active ON event_types (is_active) WHERE is_active = true;