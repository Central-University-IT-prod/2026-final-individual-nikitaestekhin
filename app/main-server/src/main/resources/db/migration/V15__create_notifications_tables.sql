CREATE TABLE IF NOT EXISTS notification_channels
(
    id         UUID PRIMARY KEY         DEFAULT gen_random_uuid(),
    type       VARCHAR(50)  NOT NULL CHECK (type IN ('TELEGRAM', 'EMAIL')),
    address    VARCHAR(255) NOT NULL,
    name       VARCHAR(255),
    is_active  BOOLEAN                  DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_channels_active ON notification_channels (is_active);

CREATE TABLE IF NOT EXISTS notification_rules
(
    id                    UUID PRIMARY KEY         DEFAULT gen_random_uuid(),
    name                  VARCHAR(255) NOT NULL,
    event_type            VARCHAR(100),
    severity              VARCHAR(50) CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    feature_id            UUID,
    review_group_id       UUID,
    message_template      TEXT,
    rate_limit            INTEGER,
    rate_limit_window_sec INTEGER                  DEFAULT 3600,
    is_active             BOOLEAN                  DEFAULT TRUE,
    created_at            TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at            TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_rules_active ON notification_rules (is_active);


CREATE TABLE IF NOT EXISTS notification_rule_channels
(
    rule_id    UUID NOT NULL REFERENCES notification_rules (id) ON DELETE CASCADE,
    channel_id UUID NOT NULL REFERENCES notification_channels (id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    PRIMARY KEY (rule_id, channel_id)
);