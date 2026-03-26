CREATE TABLE review_groups
(
    id          UUID PRIMARY KEY      DEFAULT gen_random_uuid(),
    name        VARCHAR(255) NOT NULL UNIQUE,
    description TEXT,
    quorum_size INTEGER      NOT NULL CHECK (quorum_size >= 1),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE experimenter_groups
(
    experimenter_id UUID        NOT NULL,
    group_id        UUID        NOT NULL REFERENCES review_groups (id) ON DELETE CASCADE,
    assigned_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    assigned_by     UUID        NOT NULL,
    PRIMARY KEY (experimenter_id, group_id)
);
CREATE INDEX idx_exp_groups_user ON experimenter_groups (experimenter_id);
CREATE INDEX idx_exp_groups_group ON experimenter_groups (group_id);

CREATE TABLE reviewer_groups
(
    reviewer_id UUID        NOT NULL,
    group_id    UUID        NOT NULL REFERENCES review_groups (id) ON DELETE CASCADE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    assigned_by UUID        NOT NULL,
    PRIMARY KEY (reviewer_id, group_id)
);
CREATE INDEX idx_rev_groups_user ON reviewer_groups (reviewer_id);
CREATE INDEX idx_rev_groups_group ON reviewer_groups (group_id);