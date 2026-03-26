CREATE TABLE metrics
(
    id             UUID                     NOT NULL PRIMARY KEY,
    metric_key     VARCHAR(255)             NOT NULL UNIQUE,
    description    VARCHAR(1024),
    dsl_expression VARCHAR(1024)            NOT NULL,
    compiled_ast   VARCHAR(1024)            NOT NULL,
    is_active      BOOLEAN                  NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);