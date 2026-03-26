use anyhow::{Context, Result};
use dashmap::DashMap;
use jsonschema::Validator;
use serde_json::Value;
use sqlx::PgPool;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::RwLock;
use tracing::{debug, info, warn};

pub struct CompiledSchema {
    pub validator: Arc<Validator>,
}

pub struct SchemaCache {
    pool: Arc<PgPool>,
    ttl: Duration,
    schemas: DashMap<String, Arc<CompiledSchema>>,
    last_refresh: RwLock<std::time::Instant>,
}

impl SchemaCache {
    pub fn new(pool: Arc<PgPool>, ttl: Duration) -> Self {
        Self {
            pool,
            ttl,
            schemas: DashMap::new(),
            last_refresh: RwLock::new(std::time::Instant::now() - ttl),
        }
    }

    pub async fn get_schema(&self, event_type: &str) -> Result<Arc<CompiledSchema>, String> {
        if let Some(schema) = self.schemas.get(event_type) {
            return Ok(schema.clone());
        }

        let now = std::time::Instant::now();
        let mut last_refresh = self.last_refresh.write().await;

        if now.duration_since(*last_refresh) > self.ttl {
            if let Err(e) = self.refresh_schemas().await {
                warn!(error = %e, "Schema cache refresh failed");
            } else {
                *last_refresh = now;
            }
        }
        drop(last_refresh);

        self.schemas
            .get(event_type)
            .map(|s| Ok(s.clone()))
            .unwrap_or_else(|| Err(format!("Unknown event_type: {}", event_type)))
    }

    async fn refresh_schemas(&self) -> Result<()> {
        let rows: Vec<(String, serde_json::Value)> = sqlx::query_as(
            "SELECT event_key, validation_schema FROM event_types WHERE is_active = true",
        )
        .fetch_all(&*self.pool)
        .await
        .context("Failed to fetch schemas from PostgreSQL")?;

        let new_cache = DashMap::new();
        for (key, schema_json) in rows {
            let raw = serde_json::to_string(&schema_json).context("Failed to serialize schema")?;
            let value: Value = serde_json::from_str(&raw).context("Failed to parse schema JSON")?;

            let compiled = jsonschema::validator_for(&value)
                .context(format!("Invalid schema for event_type: {}", key))?;

            new_cache.insert(
                key.clone(),
                Arc::new(CompiledSchema {
                    validator: Arc::new(compiled),
                }),
            );
            debug!(event_type = %key, "Cached schema");
        }

        self.schemas.clear();
        for (k, v) in new_cache {
            self.schemas.insert(k, v);
        }

        info!(count = self.schemas.len(), "Schema cache refreshed");
        Ok(())
    }

    pub async fn initialize(&self) -> Result<()> {
        self.refresh_schemas().await
    }
}
