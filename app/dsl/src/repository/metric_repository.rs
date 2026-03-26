use anyhow::{Context, Result};
use sqlx::FromRow;
use std::sync::Arc;
use uuid::Uuid;

#[derive(Debug, Clone, FromRow)]
#[allow(dead_code)]
pub struct MetricRecord {
    pub id: Uuid,
    pub metric_key: String,
    pub description: Option<String>,
    pub dsl_expression: String,
    pub compiled_ast: String,
    pub is_active: bool,
}

pub struct MetricRepository {
    pool: Arc<sqlx::PgPool>,
}

impl MetricRepository {
    pub fn new(pool: Arc<sqlx::PgPool>) -> Self {
        Self { pool }
    }

    pub async fn get_by_keys(&self, keys: &[String]) -> Result<Vec<MetricRecord>> {
        if keys.is_empty() {
            return Ok(Vec::new());
        }

        let records = sqlx::query_as::<_, MetricRecord>(
            r#"
            SELECT id, metric_key, description, dsl_expression, compiled_ast, is_active
            FROM metrics
            WHERE metric_key = ANY($1) AND is_active = TRUE
            "#,
        )
        .bind(keys)
        .fetch_all(&*self.pool)
        .await
        .context("Failed to query metrics from PostgreSQL")?;

        Ok(records)
    }
}
