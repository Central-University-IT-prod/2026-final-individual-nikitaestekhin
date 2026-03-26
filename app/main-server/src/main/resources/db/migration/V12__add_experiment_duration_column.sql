ALTER TABLE experiment_versions
    ADD COLUMN duration_seconds BIGINT NOT NULL DEFAULT 604800;

-- 60 seconds = 1 minute
ALTER TABLE experiment_versions
    ADD CONSTRAINT chk_duration_seconds_min
        CHECK (duration_seconds >= 60);

-- 31536000 seconds = 1 year
ALTER TABLE experiment_versions
    ADD CONSTRAINT chk_duration_seconds_max
        CHECK (duration_seconds <= 31536000);