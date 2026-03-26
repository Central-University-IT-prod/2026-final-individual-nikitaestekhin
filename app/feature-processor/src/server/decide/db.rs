use anyhow::Result;
use sqlx::{PgPool, Row};
use uuid::Uuid;

use crate::server::decide::types::RolloutConfig;

use super::types::{ExperimentVariant, ExperimentVersion, FeatureFlag};
use tracing::debug;

pub struct DatabaseManager {
    pool: PgPool,
}

impl DatabaseManager {
    pub fn new(pool: PgPool) -> Self {
        Self { pool }
    }

    pub async fn get_feature(&self, feature_key: &str) -> Result<Option<FeatureFlag>> {
        let feature = sqlx::query_as::<_, FeatureFlag>(
            r#"
            SELECT id, feature_key, feature_type, default_value, is_active
            FROM features
            WHERE feature_key = $1 AND is_active = true
            "#,
        )
        .bind(feature_key)
        .fetch_optional(&self.pool)
        .await?;

        Ok(feature)
    }

    pub async fn get_active_experiment(
        &self,
        feature_key: &str,
    ) -> Result<Option<ExperimentVersion>> {
        let experiment = sqlx::query(
            r#"
            SELECT 
                ev.id, ev.experiment_id, ev.version_number, ev.status,
                ev.audience_percentage, ev.targeting_dsl_compiled, ev.started_at,
                e.feature_key
            FROM experiment_versions ev
            JOIN experiments e ON ev.experiment_id = e.id
            WHERE e.feature_key = $1
              AND ev.status IN ('RUNNING', 'PAUSED')
            ORDER BY ev.started_at DESC
            LIMIT 1
            "#,
        )
        .bind(feature_key)
        .fetch_optional(&self.pool)
        .await?;

        if let Some(row) = experiment {
            let variants = self.get_experiment_variants(row.get("id")).await?;

            let exp_version = ExperimentVersion {
                id: row.get("id"),
                experiment_id: row.get("experiment_id"),
                feature_key: row.get("feature_key"),
                version_number: row.get("version_number"),
                status: row.get("status"),
                audience_percentage: row.get("audience_percentage"),
                targeting_dsl_compiled: row.get("targeting_dsl_compiled"),
                variants,
                started_at: row.get("started_at"),
            };

            return Ok(Some(exp_version));
        }

        Ok(None)
    }

    pub async fn get_experiment_variants(
        &self,
        version_id: Uuid,
    ) -> Result<Vec<ExperimentVariant>> {
        let variants = sqlx::query_as::<_, ExperimentVariant>(
            r#"
            SELECT id, name, value, weight, false as is_control
            FROM experiment_variants
            WHERE experiment_version_id = $1
            ORDER BY weight DESC
            "#,
        )
        .bind(version_id)
        .fetch_all(&self.pool)
        .await?;

        Ok(variants)
    }

    pub async fn save_decision(
        &self,
        record: &super::types::ExperimentDecisionRecord,
    ) -> Result<()> {
        sqlx::query(
            r#"
            INSERT INTO experiment_decisions (
                decision_id, subject_id, feature_key, experiment_id, 
                variant_id, value, created_at
            ) VALUES ($1, $2, $3, $4, $5, $6, NOW())
            ON CONFLICT (decision_id) DO NOTHING
            "#,
        )
        .bind(record.decision_id)
        .bind(&record.subject_id)
        .bind(&record.feature_key)
        .bind(record.experiment_id)
        .bind(record.variant_id)
        .bind(&record.value)
        .execute(&self.pool)
        .await?;

        debug!(event = "decision_saved", decision_id = %record.decision_id);
        Ok(())
    }


    pub async fn get_active_rollout_config(
        &self,
        feature_key: &str,
    ) -> Result<Option<RolloutConfig>> {
        let rollout = sqlx::query(
            r#"
            SELECT 
                rc.id, rc.experiment_id, rc.variant_id, rc.default_value,
                rc.start_time, rc.end_time, rc.enabled
            FROM rollout_configs rc
            JOIN experiments e ON rc.experiment_id = e.id
            WHERE e.feature_key = $1
              AND rc.enabled = true
              AND rc.end_time > NOW()
            ORDER BY rc.start_time DESC
            LIMIT 1
            "#,
        )
        .bind(feature_key)
        .fetch_optional(&self.pool)
        .await?;

        if let Some(row) = rollout {
            let config = RolloutConfig {
                id: row.get("id"),
                experiment_id: row.get("experiment_id"),
                variant_id: row.get("variant_id"),
                default_value: row.get("default_value"),
                start_time: row.get("start_time"),
                end_time: row.get("end_time"),
                enabled: row.get("enabled"),
            };
            return Ok(Some(config));
        }

        Ok(None)
    }

    pub async fn get_variant_value(&self, variant_id: Uuid) -> Result<Option<String>> {
        let value = sqlx::query_scalar::<_, String>(
            r#"
            SELECT value
            FROM experiment_variants
            WHERE id = $1
            "#,
        )
        .bind(variant_id)
        .fetch_optional(&self.pool)
        .await?;

        Ok(value)
    }
}
