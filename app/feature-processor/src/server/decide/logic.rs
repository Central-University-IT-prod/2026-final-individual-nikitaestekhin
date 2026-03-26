use anyhow::Result;
use chrono::Utc;
use sha2::{Digest, Sha256};
use std::sync::Arc;
use uuid::Uuid;

use super::cache::CacheManager;
use super::db::DatabaseManager;
use super::dsl::DslClient;
use super::types::{
    Decision, ExperimentDecisionRecord, ExperimentVersion, FeatureValueRequest,
    FeatureValueResponse,
};
use crate::config::Config;
use crate::server::decide::types::RolloutConfig;
use tracing::{debug, info};

pub struct DecisionLogic {
    config: Config,
    db: Arc<DatabaseManager>,
    cache: Arc<CacheManager>,
    dsl_client: Arc<DslClient>,
}

impl DecisionLogic {
    pub fn new(
        config: Config,
        db: Arc<DatabaseManager>,
        cache: Arc<CacheManager>,
        dsl_client: Arc<DslClient>,
    ) -> Self {
        Self {
            config,
            db,
            cache,
            dsl_client,
        }
    }

    pub async fn evaluate_feature(&self, req: &FeatureValueRequest) -> Result<Decision> {
        if let Some(cached_decision) = self
            .cache
            .get_decision(&req.subject_id, &req.feature_key)
            .await?
        {
            return Ok(cached_decision);
        }

        let feature = self.db.get_feature(&req.feature_key).await?;
        let default_value = feature
            .as_ref()
            .map(|f| f.default_value.clone())
            .unwrap_or_else(|| String::new());

        let experiment = match self.db.get_active_experiment(&req.feature_key).await? {
            Some(exp) => exp,
            None => {
                debug!(event = "no_experiment", feature_key = %req.feature_key, "No active experiment");
                let rollout = self.db.get_active_rollout_config(&req.feature_key).await?;

                if let Some(config) = rollout {
                    debug!(event = "rollout_found", feature_key = %req.feature_key, "Active rollout found");
                    return self.evaluate_rollout(req, &config).await;
                }

                return Ok(self.create_default_decision(&default_value, None, None));
            }
        };

        if self
            .cache
            .check_cooldown(&req.subject_id, self.config.cooldown_seconds as i64)
            .await?
        {
            debug!(event = "cooldown_active", "Subject in cooldown period");
            return Ok(self.create_default_decision(&default_value, None, None));
        }

        let active_count = self
            .cache
            .get_active_experiments_count(&req.subject_id)
            .await?;
        if active_count >= self.config.max_active_experiments_per_subject {
            debug!(event = "max_experiments_reached", count = %active_count, "Subject reached max active experiments");
            return Ok(self.create_default_decision(&default_value, None, None));
        }

        if !self
            .evaluate_targeting(&experiment, &req.subject_attributes)
            .await?
        {
            debug!(event = "targeting_failed", "Subject failed targeting check");
            return Ok(self.create_default_decision(&default_value, None, None));
        }

        let (variant_value, variant_id, is_default_variant) =
            self.select_variant(&req.subject_id, &experiment, &default_value);

        let decision = Decision {
            value: variant_value,
            variant_id,
            experiment_id: experiment.experiment_id,
        };

        self.cache
            .save_decision(&req.subject_id, &req.feature_key, &decision)
            .await?;

        self.db
            .save_decision(&ExperimentDecisionRecord {
                decision_id: Uuid::new_v4(),
                subject_id: req.subject_id.clone(),
                feature_key: req.feature_key.clone(),
                experiment_id: Some(decision.experiment_id),
                variant_id: if is_default_variant {
                    None
                } else {
                    Some(decision.variant_id)
                },
                value: decision.value.clone(),
            })
            .await?;

        if !is_default_variant {
            self.cache
                .update_cooldown(&req.subject_id, self.config.cooldown_seconds as i64)
                .await?;

            self.cache
                .increment_active_experiments(&req.subject_id)
                .await?;

            info!(
                event = "decision_made",
                experiment_id = %decision.experiment_id,
                variant_id = %decision.variant_id,
                "Decision made for subject (non-default variant)"
            );
        } else {
            info!(
                event = "decision_made",
                experiment_id = %decision.experiment_id,
                "Decision made for subject (default variant)"
            );
        }

        Ok(decision)
    }

    async fn evaluate_rollout(
        &self,
        req: &FeatureValueRequest,
        config: &RolloutConfig,
    ) -> Result<Decision> {
        let rollout_percentage = self.calculate_rollout_percentage(config);

        debug!(
            event = "rollout_percentage",
            feature_key = %req.feature_key,
            percentage = %rollout_percentage,
            "Calculated rollout percentage"
        );

        if rollout_percentage <= 0.0 {
            return Ok(self.create_default_decision(&config.default_value, Some(config.experiment_id), None));
        }

        let hash = self.hash_subject_rollout(&req.subject_id, &req.feature_key, &config.id);
        let normalized = (hash % 10000) as f64;
        let bucket = normalized / 100.0; // 0-100

        debug!(
            event = "rollout_hash",
            subject_id = %req.subject_id,
            hash = %normalized,
            bucket = %bucket,
            threshold = %rollout_percentage,
            value_default = %config.default_value,
            "Rollout hash calculation"
        );

        if bucket < rollout_percentage {
            let variant_value = self.db.get_variant_value(config.variant_id).await?
                .unwrap_or_else(|| config.default_value.clone());
            let decision = Decision {
                value: variant_value,
                variant_id: config.variant_id,
                experiment_id: config.experiment_id,
            };

            self.db
                .save_decision(&ExperimentDecisionRecord {
                    decision_id: Uuid::new_v4(),
                    subject_id: req.subject_id.clone(),
                    feature_key: req.feature_key.clone(),
                    experiment_id: Some(config.experiment_id),
                    variant_id: Some(config.variant_id),
                    value: decision.value.clone(),
                })
                .await?;

            info!(
                event = "rollout_decision",
                experiment_id = %config.experiment_id,
                variant_id = %config.variant_id,
                percentage = %rollout_percentage,
                default_value = %config.default_value,
                new_value = %decision.value,
                "Subject selected for rollout"
            );

            Ok(decision)
        } else {
            info!(
                event = "rollout_default",
                experiment_id = %config.experiment_id,
                percentage = %rollout_percentage,
                "Subject not selected for rollout (default value)"
            );

            Ok(self.create_default_decision(&config.default_value, Some(config.experiment_id), None))
        }
    }

    fn select_variant<'a>(
        &self,
        subject_id: &str,
        experiment: &'a ExperimentVersion,
        default_value: &str,
    ) -> (String, Uuid, bool) {
        if experiment.variants.is_empty() {
            return (default_value.to_string(), Uuid::nil(), true);
        }

        let audience_percentage = experiment.audience_percentage as f64;
        let default_weight = 100.0 - audience_percentage;

        let hash = self.hash_subject_experiment(subject_id, &experiment.experiment_id);
        let normalized = (hash % 10000) as f64;
        let bucket = normalized / 100.0;

        let mut cumulative = 0.0;

        cumulative += default_weight;
        if bucket < cumulative {
            return (default_value.to_string(), Uuid::nil(), true);
        }

        for variant in &experiment.variants {
            let variant_weight = (variant.weight as f64) * (audience_percentage / 100.0);
            cumulative += variant_weight;
            if bucket < cumulative {
                return (variant.value.clone(), variant.id, false);
            }
       }

        let last_variant = experiment.variants.last().unwrap();
        (last_variant.value.clone(), last_variant.id, false)
    }

    fn hash_subject_experiment(&self, subject_id: &str, experiment_id: &Uuid) -> u64 {
        let mut hasher = Sha256::new();
        hasher.update(format!("{}:{}", subject_id, experiment_id).as_bytes());
        let result = hasher.finalize();
        u64::from_be_bytes(result[0..8].try_into().unwrap())
    }

    async fn evaluate_targeting(
        &self,
        experiment: &ExperimentVersion,
        attributes: &String,
    ) -> Result<bool> {
        match &experiment.targeting_dsl_compiled {
            Some(dsl) if !dsl.is_empty() => self.dsl_client.evaluate(Some(dsl), attributes).await,
            _ => Ok(true),
        }
    }

    fn create_default_decision(
        &self,
        value: &str,
        experiment_id: Option<Uuid>,
        variant_id: Option<Uuid>,
    ) -> Decision {
        Decision {
            value: value.to_string(),
            variant_id: variant_id.unwrap_or(Uuid::nil()),
            experiment_id: experiment_id.unwrap_or(Uuid::nil()),
        }
    }

    pub fn decision_to_response(&self, decision: &Decision) -> FeatureValueResponse {
        FeatureValueResponse::from_decision(decision)
    }

    fn calculate_rollout_percentage(&self, config: &RolloutConfig) -> f64 {
        let now = Utc::now();

        if now < config.start_time {
            return 0.0;
        }

        if now >= config.end_time {
            return 100.0;
        }

        let total_duration = (config.end_time - config.start_time).num_seconds() as f64;
        let elapsed_time = (now - config.start_time).num_seconds() as f64;

        if total_duration <= 0.0 {
            return 100.0;
        }

        (elapsed_time / total_duration) * 100.0
    }

    fn hash_subject_rollout(&self, subject_id: &str, feature_key: &str, rollout_id: &Uuid) -> u64 {
        let mut hasher = Sha256::new();
        hasher.update(format!("{}:{}:{}", subject_id, feature_key, rollout_id).as_bytes());
        let result = hasher.finalize();
        u64::from_be_bytes(result[0..8].try_into().unwrap())
    }
}
