CREATE TABLE event_processing_metrics
(
    id                     BIGSERIAL PRIMARY KEY,
    experiment_id          VARCHAR(255) NOT NULL,
    event_type             VARCHAR(255) NOT NULL,
    success_count          INTEGER               DEFAULT 0,
    validation_error_count INTEGER               DEFAULT 0,
    event_date             DATE         NOT NULL DEFAULT CURRENT_DATE,

    UNIQUE (experiment_id, event_type, event_date)
);

CREATE INDEX idx_event_metrics_experiment ON event_processing_metrics (experiment_id);