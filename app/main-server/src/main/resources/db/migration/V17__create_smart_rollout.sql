CREATE TABLE IF NOT EXISTS rollout_configs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    experiment_id   UUID NOT NULL UNIQUE,
    variant_id      UUID NOT NULL,
    default_value   TEXT NOT NULL,
    start_time      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    end_time        TIMESTAMPTZ NOT NULL,
    enabled         BOOLEAN NOT NULL DEFAULT TRUE,
    comment         TEXT,
    
    CONSTRAINT fk_rollout_experiment 
        FOREIGN KEY (experiment_id) 
        REFERENCES experiments(id) 
        ON DELETE CASCADE
);
