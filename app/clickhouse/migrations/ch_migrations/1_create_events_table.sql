CREATE TABLE IF NOT EXISTS events
(
    event_type    LowCardinality(String),
    created_at    DateTime64(3),
    saved_at      DateTime64(3) DEFAULT now64(3),
    session_id    UUID,
    experiment_id UUID,
    subject_id    UUID,
    variant_id    UUID,
    event_id      UUID,
    int_props     Map(String, Int64),
    str_props     Map(String, String)
) ENGINE = ReplacingMergeTree
      ORDER BY (event_id, created_at)
      PARTITION BY toYYYYMM(created_at)
      SETTINGS index_granularity = 8192;