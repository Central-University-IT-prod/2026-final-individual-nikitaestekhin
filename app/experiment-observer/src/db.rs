use anyhow::{Context, Result};
use sqlx::{PgPool, Row};
use tracing::{debug, info, warn};
use uuid::Uuid;

pub struct DatabaseManager {
    pub pool: PgPool,
}

impl DatabaseManager {
    pub fn new(pool: PgPool) -> Self {
        Self { pool }
    }

    pub async fn get_running_experiments(
        &self,
    ) -> Result<Vec<crate::worker::executor::ExperimentVersion>> {
        let query = r#"
            SELECT 
                id, experiment_id, version_number, status,
                guardrail_dsl_compiled, guardrail_check_frequency_sec,
                guardrail_window_sec, duration_seconds, started_at, metric_ids
            FROM experiment_versions
            WHERE status = 'RUNNING'
            AND guardrail_dsl_compiled IS NOT NULL
            AND (started_at + (duration_seconds || ' seconds')::interval) > NOW()
        "#;

        let rows = sqlx::query(query)
            .fetch_all(&self.pool)
            .await
            .context("Failed to fetch running experiments")?;

        info!(
            count = rows.len(),
            "Fetched running experiments for guardrail check"
        );

        let experiments = rows
            .into_iter()
            .map(|row| {
                Ok(crate::worker::executor::ExperimentVersion {
                    id: row.get("id"),
                    experiment_id: row.get("experiment_id"),
                    version_number: row.get("version_number"),
                    status: row.get("status"),
                    guardrail_dsl_compiled: row.get("guardrail_dsl_compiled"),
                    guardrail_check_frequency_sec: row.get("guardrail_check_frequency_sec"),
                    guardrail_window_sec: row.get("guardrail_window_sec"),
                    duration_seconds: row.get("duration_seconds"),
                    started_at: row.get("started_at"),
                    metric_ids: row.get("metric_ids"),
                })
            })
            .collect::<Result<Vec<_>>>()?;

        Ok(experiments)
    }

    pub async fn get_experiment_variants(
        &self,
        experiment_version_id: Uuid,
    ) -> Result<Vec<crate::worker::executor::ExperimentVariant>> {
        let variants = sqlx::query_as::<_, crate::worker::executor::ExperimentVariant>(
            r#"
            SELECT id, experiment_version_id, name, value, weight
            FROM experiment_variants
            WHERE experiment_version_id = $1
            ORDER BY weight DESC
            "#,
        )
        .bind(experiment_version_id)
        .fetch_all(&self.pool)
        .await
        .context("Failed to fetch experiment variants")?;

        debug!(
            experiment_version_id = %experiment_version_id,
            count = variants.len(),
            "Fetched experiment variants"
        );

        Ok(variants)
    }

    pub async fn log_guardrail_trigger(
        &self,
        experiment_version_id: Uuid,
        metric_id: Uuid,
        threshold_value: f64,
        actual_value: f64,
        window_sec: i32,
        action_taken: String,
    ) -> Result<()> {
        sqlx::query(
            r#"
            INSERT INTO guardrail_triggers 
            (experiment_version_id, metric_id, threshold_value, actual_value, window_sec, action_taken)
            VALUES ($1, $2, $3, $4, $5, $6)
            "#,
        )
        .bind(experiment_version_id)
        .bind(metric_id)
        .bind(threshold_value)
        .bind(actual_value)
        .bind(window_sec)
        .bind(action_taken)
        .execute(&self.pool)
        .await
        .context("Failed to log guardrail trigger")?;

        info!(
            event = "guardrail_trigger_logged",
            experiment_version_id = %experiment_version_id,
            metric_id = %metric_id,
            actual_value = actual_value,
            threshold_value = threshold_value,
            "Guardrail trigger logged to database"
        );

        Ok(())
    }

    pub async fn pause_experiment_version(
        &self,
        experiment_version_id: Uuid,
        reason: &str,
    ) -> Result<()> {
        let result = sqlx::query(
            r#"
            UPDATE experiment_versions 
            SET status = 'PAUSED', paused_at = NOW(), updated_at = NOW()
            WHERE id = $1 AND status = 'RUNNING'
            "#,
        )
        .bind(experiment_version_id)
        .execute(&self.pool)
        .await
        .context("Failed to pause experiment version")?;

        if result.rows_affected() > 0 {
            info!(
                event = "experiment_paused",
                experiment_version_id = %experiment_version_id,
                reason = reason,
                "Experiment version paused"
            );
        } else {
            debug!(
                experiment_version_id = %experiment_version_id,
                "Experiment version was not paused (already changed status)"
            );
        }

        Ok(())
    }

    pub async fn complete_experiment_version(
        &self,
        experiment_version_id: Uuid,
        reason: &str,
    ) -> Result<()> {
        let result = sqlx::query(
            r#"
            UPDATE experiment_versions 
            SET status = 'COMPLETED', completed_at = NOW(), updated_at = NOW()
            WHERE id = $1 AND status IN ('RUNNING', 'PAUSED')
            "#,
        )
        .bind(experiment_version_id)
        .execute(&self.pool)
        .await
        .context("Failed to complete experiment version")?;

        if result.rows_affected() > 0 {
            info!(
                event = "experiment_completed",
                experiment_version_id = %experiment_version_id,
                reason = reason,
                "Experiment version completed"
            );
        } else {
            debug!(
                experiment_version_id = %experiment_version_id,
                "Experiment version was not completed (already changed status)"
            );
        }

        Ok(())
    }

    pub async fn get_last_guardrail_check(
        &self,
        experiment_version_id: Uuid,
    ) -> Result<Option<chrono::DateTime<chrono::Utc>>> {
        let result: Option<chrono::DateTime<chrono::Utc>> = sqlx::query_scalar(
            r#"
            SELECT last_check_at 
            FROM experiment_guardrail_checks 
            WHERE experiment_version_id = $1
            "#,
        )
        .bind(experiment_version_id)
        .fetch_optional(&self.pool)
        .await
        .ok()
        .flatten();

        Ok(result)
    }

    pub async fn update_last_guardrail_check(
        &self,
        experiment_version_id: Uuid,
        timestamp: chrono::DateTime<chrono::Utc>,
    ) -> Result<()> {
        sqlx::query(
            r#"
            INSERT INTO experiment_guardrail_checks (experiment_version_id, last_check_at)
            VALUES ($1, $2)
            ON CONFLICT (experiment_version_id) 
            DO UPDATE SET last_check_at = $2
            "#,
        )
        .bind(experiment_version_id)
        .bind(timestamp)
        .execute(&self.pool)
        .await?;
        // .context("Failed to update last guardrail check")?;

        Ok(())
    }

    pub async fn disable_rollout(&self, rollout_id: Uuid, reason: &str) -> Result<()> {
        let rollout_info: Option<(Uuid, String)> = sqlx::query_as(
            r#"
        SELECT experiment_id, default_value
        FROM rollout_configs
        WHERE id = $1 AND enabled = true
        "#,
        )
        .bind(rollout_id)
        .fetch_optional(&self.pool)
        .await?;

        let (experiment_id, default_value) = match rollout_info {
            Some(info) => info,
            None => {
                debug!(
                    rollout_id = %rollout_id,
                    "Rollout was not disabled (already changed or not found)"
                );
                return Ok(());
            }
        };

        let result = sqlx::query(
            r#"
        UPDATE rollout_configs
        SET enabled = false
        WHERE id = $1 AND enabled = true
        "#,
        )
        .bind(rollout_id)
        .execute(&self.pool)
        .await?;

        if result.rows_affected() > 0 {
            info!(
                event = "rollout_disabled",
                rollout_id = %rollout_id,
                reason = reason,
                "Rollout disabled due to guardrail trigger"
            );

            let feature_update_result = sqlx::query(
                r#"
            UPDATE features
            SET default_value = $1, updated_at = NOW()
            WHERE feature_key = (
                SELECT feature_key FROM experiments WHERE id = $2
            )
            "#,
            )
            .bind(&default_value)
            .bind(experiment_id)
            .execute(&self.pool)
            .await?;

            if feature_update_result.rows_affected() > 0 {
                info!(
                    event = "feature_default_updated",
                    rollout_id = %rollout_id,
                    experiment_id = %experiment_id,
                    new_default_value = %default_value,
                    "Feature default_value updated after rollout disabled"
                );
            } else {
                warn!(
                    event = "feature_default_update_failed",
                    rollout_id = %rollout_id,
                    experiment_id = %experiment_id,
                    "Failed to update feature default_value (experiment not found or feature_key mismatch)"
                );
            }
        } else {
            debug!(
                rollout_id = %rollout_id,
                "Rollout was not disabled (already changed)"
            );
        }

        Ok(())
    }

    pub async fn get_active_rollouts(&self) -> Result<Vec<crate::worker::executor::RolloutConfig>> {
        let query = r#"
            SELECT 
                rc.id, rc.experiment_id, rc.variant_id, rc.default_value,
                rc.start_time, rc.end_time, rc.enabled,
                ev.guardrail_dsl_compiled, ev.guardrail_check_frequency_sec,
                ev.guardrail_window_sec, ev.metric_ids
            FROM rollout_configs rc
            JOIN experiments e ON rc.experiment_id = e.id
            LEFT JOIN experiment_versions ev ON e.id = ev.experiment_id
            WHERE rc.enabled = true
              AND rc.end_time > NOW()
              AND ev.guardrail_dsl_compiled IS NOT NULL
        "#;

        let rows = sqlx::query(query)
            .fetch_all(&self.pool)
            .await
            .context("Failed to fetch active rollouts")?;

        info!(
            count = rows.len(),
            "Fetched active rollouts for guardrail check"
        );

        let rollouts = rows
            .into_iter()
            .map(|row| {
                Ok(crate::worker::executor::RolloutConfig {
                    id: row.get("id"),
                    experiment_id: row.get("experiment_id"),
                    variant_id: row.get("variant_id"),
                    default_value: row.get("default_value"),
                    start_time: row.get("start_time"),
                    end_time: row.get("end_time"),
                    enabled: row.get("enabled"),
                    guardrail_dsl_compiled: row.get("guardrail_dsl_compiled"),
                    guardrail_check_frequency_sec: row.get("guardrail_check_frequency_sec"),
                    guardrail_window_sec: row.get("guardrail_window_sec"),
                    metric_ids: row.get("metric_ids"),
                })
            })
            .collect::<Result<Vec<_>>>()?;

        Ok(rollouts)
    }
}
