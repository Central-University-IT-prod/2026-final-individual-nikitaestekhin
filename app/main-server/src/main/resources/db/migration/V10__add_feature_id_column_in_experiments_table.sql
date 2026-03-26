ALTER TABLE experiments
    ADD COLUMN feature_id UUID REFERENCES features (id);

CREATE INDEX idx_exp_feature_id ON experiments (feature_id);

UPDATE experiments e
SET feature_id = f.id
FROM features f
WHERE e.feature_key = f.feature_key
  AND e.feature_id IS NULL;

ALTER TABLE experiments
    ALTER COLUMN feature_id SET NOT NULL;