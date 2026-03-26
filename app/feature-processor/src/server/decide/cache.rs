use anyhow::{Context, Result};
use chrono::Utc;
use redis::{aio::ConnectionManager, cmd};
use tracing::{debug, warn};

use super::types::{
    ACTIVE_EXPERIMENTS_PREFIX, CACHE_TTL_SECONDS, COOLDOWN_PREFIX, CachedDecision,
    DECISION_CACHE_PREFIX, Decision,
};

#[derive(Clone)]
pub struct CacheManager {
    manager: ConnectionManager,
}

impl CacheManager {
    pub async fn new(redis_url: &str) -> Result<Self> {
        let client = redis::Client::open(redis_url).context("Failed to create Redis client")?;

        let manager = ConnectionManager::new(client)
            .await
            .context("Failed to create Redis connection manager")?;

        Ok(Self { manager })
    }

    pub async fn test_connection(&self) -> Result<()> {
        let mut conn = self.manager.clone();
        let _: () = cmd("PING")
            .query_async(&mut conn)
            .await
            .context("Redis ping failed")?;
        Ok(())
    }

    pub async fn get_decision(
        &self,
        subject_id: &str,
        feature_key: &str,
    ) -> Result<Option<Decision>> {
        let mut conn = self.manager.clone();
        let cache_key = format!("{}{}:{}", DECISION_CACHE_PREFIX, subject_id, feature_key);

        let cached: Option<String> = cmd("GET").arg(&cache_key).query_async(&mut conn).await?;

        if let Some(cached_json) = cached {
            match serde_json::from_str::<CachedDecision>(&cached_json) {
                Ok(cached_decision) => {
                    if let Some(decision) = cached_decision.to_decision() {
                        debug!(event = "cache_hit", feature_key = %feature_key, "Decision found in cache");
                        return Ok(Some(decision));
                    }
                }
                Err(e) => {
                    warn!(error = %e, "Failed to parse cached decision");
                }
            }
        }

        Ok(None)
    }

    pub async fn save_decision(
        &self,
        subject_id: &str,
        feature_key: &str,
        decision: &Decision,
    ) -> Result<()> {
        let mut conn = self.manager.clone();
        let cache_key = format!("{}{}:{}", DECISION_CACHE_PREFIX, subject_id, feature_key);

        let cached_decision = CachedDecision::from_decision(decision);
        let decision_json =
            serde_json::to_string(&cached_decision).context("Failed to serialize decision")?;

        let _: () = cmd("SET")
            .arg(&cache_key)
            .arg(&decision_json)
            .arg("EX")
            .arg(CACHE_TTL_SECONDS)
            .query_async(&mut conn)
            .await?;

        debug!(event = "cache_save", feature_key = %feature_key, "Decision saved to cache");
        Ok(())
    }

    pub async fn check_cooldown(&self, subject_id: &str, cooldown_seconds: i64) -> Result<bool> {
        let mut conn = self.manager.clone();
        let cooldown_key = format!("{}{}", COOLDOWN_PREFIX, subject_id);

        let last_experiment_time: Option<i64> =
            cmd("GET").arg(&cooldown_key).query_async(&mut conn).await?;

        if let Some(last_time) = last_experiment_time {
            let now = Utc::now().timestamp();
            let elapsed = now - last_time;
            if elapsed < cooldown_seconds {
                debug!(event = "cooldown_active", elapsed_seconds = %elapsed, "Subject in cooldown period");
                return Ok(true);
            }
        }

        Ok(false)
    }

    pub async fn update_cooldown(&self, subject_id: &str, cooldown_seconds: i64) -> Result<()> {
        let mut conn = self.manager.clone();
        let cooldown_key = format!("{}{}", COOLDOWN_PREFIX, subject_id);
        let now = Utc::now().timestamp();

        let _: () = cmd("SET")
            .arg(&cooldown_key)
            .arg(now)
            .arg("EX")
            .arg(cooldown_seconds)
            .query_async(&mut conn)
            .await?;

        Ok(())
    }

    pub async fn get_active_experiments_count(&self, subject_id: &str) -> Result<u32> {
        let mut conn = self.manager.clone();
        let key = format!("{}{}", ACTIVE_EXPERIMENTS_PREFIX, subject_id);

        let count: Option<u32> = cmd("GET").arg(&key).query_async(&mut conn).await?;

        Ok(count.unwrap_or(0))
    }

    pub async fn increment_active_experiments(&self, subject_id: &str) -> Result<()> {
        let mut conn = self.manager.clone();
        let key = format!("{}{}", ACTIVE_EXPERIMENTS_PREFIX, subject_id);

        let _: () = cmd("INCR").arg(&key).query_async(&mut conn).await?;
        Ok(())
    }
}
