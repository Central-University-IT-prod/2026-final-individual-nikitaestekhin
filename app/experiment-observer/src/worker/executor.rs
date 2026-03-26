use crate::db::DatabaseManager;
use crate::grpc::DslClient;
use crate::grpc::proto::dsl::{GuardrailExecuteRequest, MetricOperationStatus};
use crate::worker::admin_client::AdminClient;
use anyhow::{Context, Result};
use std::sync::Arc;
use tokio::sync::Mutex;
use tracing::{info, warn, debug};
use uuid::Uuid;

#[derive(Debug, Clone)]
#[allow(dead_code)]
pub struct ExperimentVersion {
    pub id: Uuid,
    pub experiment_id: Uuid,
    pub version_number: i32,
    pub status: String,
    pub guardrail_dsl_compiled: Option<String>,
    pub guardrail_check_frequency_sec: Option<i32>,
    pub guardrail_window_sec: Option<i32>,
    pub duration_seconds: i64,
    pub started_at: Option<chrono::DateTime<chrono::Utc>>,
    pub metric_ids: Vec<Uuid>,
}

#[derive(Debug, Clone)]
#[allow(dead_code)]
pub struct RolloutConfig {
    pub id: Uuid,
    pub experiment_id: Uuid,
    pub variant_id: Uuid,
    pub default_value: String,
    pub start_time: chrono::DateTime<chrono::Utc>,
    pub end_time: chrono::DateTime<chrono::Utc>,
    pub enabled: bool,
    pub guardrail_dsl_compiled: Option<String>,
    pub guardrail_check_frequency_sec: Option<i32>,
    pub guardrail_window_sec: Option<i32>,
    pub metric_ids: Vec<Uuid>,
}

#[derive(Debug)]
pub struct RolloutProcessResult {
    pub guardrail_triggered: bool,
    pub disabled: bool,
    pub completion_reason: String,
}

#[derive(Debug, Clone, sqlx::FromRow)]
#[allow(dead_code)]
pub struct ExperimentVariant {
    pub id: Uuid,
    pub experiment_version_id: Uuid,
    pub name: String,
    pub value: String,
    pub weight: i32,
}

#[derive(Debug, Clone)]
#[allow(dead_code)]
pub struct IntermediateValue {
    pub function_name: String,
    pub metric_name: String,
    pub window: Option<String>,
    pub value: f64,
    pub sample_size: u64,
}

#[derive(Debug, Clone)]
pub struct GuardrailResult {
    pub triggered: bool,
    pub metric_id: Uuid,
    pub threshold_value: f64,
    pub actual_value: f64,
    pub window_sec: i32,
    pub intermediate_values: Vec<IntermediateValue>,
}

#[derive(Debug)]
pub struct ProcessResult {
    pub guardrail_triggered: bool,
    pub completed: bool,
    pub completion_reason: String,
}

pub struct ExperimentExecutor {
    db_manager: Arc<DatabaseManager>,
    dsl_client: Arc<Mutex<DslClient>>,
    admin_client: Arc<AdminClient>,
}

impl ExperimentExecutor {
    pub fn new(
        db_manager: Arc<DatabaseManager>,
        dsl_client: Arc<Mutex<DslClient>>,
        admin_client: Arc<AdminClient>,
    ) -> Self {
        Self {
            db_manager,
            dsl_client,
            admin_client,
        }
    }

    async fn check_rollout_guardrail(
        &self,
        rollout: &RolloutConfig,
        compiled_dsl: &str,
    ) -> Result<GuardrailResult> {
        let variant_ids = vec![
            Uuid::nil().to_string(),
            rollout.variant_id.to_string(),
        ];

        let request = GuardrailExecuteRequest {
            compiled_guardrail_base64: compiled_dsl.to_string(),
            experiment_id: rollout.experiment_id.to_string(),
            variants_ids: variant_ids,
        };

        let mut dsl_client = self.dsl_client.lock().await;

        let response = dsl_client
            .execute_guardrail(request)
            .await
            .context("Failed to execute guardrail on DSL service")?;

        if response.status != MetricOperationStatus::Success as i32 {
            warn!(
                event = "dsl_guardrail_non_success",
                status = ?response.status(),
                "DSL service returned non-success status"
            );
        }

        debug!(
            event = "dsl_send_guardrail_rollout",
            variant_id = rollout.variant_id.to_string(),
            ex_id = rollout.experiment_id.to_string(),
            "Send dsl rollout request"
        );

        if response.triggered {
            let intermediate_values: Vec<IntermediateValue> = response
                .intermediate_values
                .iter()
                .map(|iv| IntermediateValue {
                    function_name: iv.function_name.clone(),
                    metric_name: iv.metric_name.clone(),
                    window: iv.window.clone(),
                    value: iv.value,
                    sample_size: iv.sample_size,
                })
                .collect();

            let actual_value = intermediate_values
                .first()
                .map(|iv| iv.value)
                .unwrap_or(0.0);

            Ok(GuardrailResult {
                triggered: true,
                metric_id: rollout.metric_ids.first().copied().unwrap_or_default(),
                threshold_value: 0.0,
                actual_value,
                window_sec: rollout.guardrail_window_sec.unwrap_or(600),
                intermediate_values,
            })
        } else {
            Ok(GuardrailResult {
                triggered: false,
                metric_id: rollout.metric_ids.first().copied().unwrap_or_default(),
                threshold_value: 0.0,
                actual_value: 0.0,
                window_sec: rollout.guardrail_window_sec.unwrap_or(600),
                intermediate_values: vec![],
            })
        }
    }

    pub async fn process_rollout(&self, rollout: &RolloutConfig) -> Result<RolloutProcessResult> {
        let now = chrono::Utc::now();

        if now >= rollout.end_time {
            info!(
                event = "rollout_time_expired",
                rollout_id = %rollout.id,
                experiment_id = %rollout.experiment_id,
                "Rollout time expired (100% reached)"
            );

            return Ok(RolloutProcessResult {
                guardrail_triggered: false,
                disabled: false,
                completion_reason: format!("time_expired|timestamp={}", now.to_rfc3339()),
            });
        }

        if let Some(compiled_dsl) = &rollout.guardrail_dsl_compiled {
            if let Some(frequency_sec) = rollout.guardrail_check_frequency_sec {
                let last_check = self
                    .db_manager
                    .get_last_guardrail_check(rollout.experiment_id)
                    .await
                    .unwrap_or(None);

                let should_check = match last_check {
                    Some(last) => (now - last).num_seconds() >= frequency_sec as i64,
                    None => true,
                };

                if should_check {
                    let guardrail_result =
                        self.check_rollout_guardrail(rollout, compiled_dsl).await?;
                    self.db_manager
                        .update_last_guardrail_check(rollout.experiment_id, now)
                        .await?;

                    if guardrail_result.triggered {
                        info!(
                            event = "rollout_guardrail_breach",
                            rollout_id = %rollout.id,
                            experiment_id = %rollout.experiment_id,
                            metric_value = guardrail_result.actual_value,
                            threshold = guardrail_result.threshold_value,
                            "Rollout guardrail threshold breached"
                        );

                        let intermediate_details: Vec<String> = guardrail_result
                            .intermediate_values
                            .iter()
                            .map(|iv| {
                                format!(
                                    "{}({})={:.4}[n={}]",
                                    iv.function_name, iv.metric_name, iv.value, iv.sample_size
                                )
                            })
                            .collect();

                        let completion_reason = format!(
                            "guardrail_triggered|timestamp={}|metric_id={}|threshold={:.4}|actual={:.4}|window_sec={}|metrics=[{}]",
                            now.to_rfc3339(),
                            guardrail_result.metric_id,
                            guardrail_result.threshold_value,
                            guardrail_result.actual_value,
                            guardrail_result.window_sec,
                            intermediate_details.join(", ")
                        );

                        self.db_manager
                            .disable_rollout(rollout.id, &completion_reason)
                            .await?;

                        // self.db_manager
                        //     .log_rollout_guardrail_trigger(
                        //         rollout.id,
                        //         rollout.experiment_id,
                        //         guardrail_result.metric_id,
                        //         guardrail_result.threshold_value,
                        //         guardrail_result.actual_value,
                        //         guardrail_result.window_sec,
                        //         "disable".to_string(),
                        //     )
                        //     .await?;

                        return Ok(RolloutProcessResult {
                            guardrail_triggered: true,
                            disabled: true,
                            completion_reason,
                        });
                    }
                }
            }
        }

        Ok(RolloutProcessResult {
            guardrail_triggered: false,
            disabled: false,
            completion_reason: String::new(),
        })
    }

    pub async fn process_experiment(
        &self,
        experiment: &ExperimentVersion,
    ) -> Result<ProcessResult> {
        let now = chrono::Utc::now();

        if let Some(started_at) = experiment.started_at {
            let end_time = started_at + chrono::Duration::seconds(experiment.duration_seconds);
            if now >= end_time {
                info!(
                    event = "experiment_duration_expired",
                    experiment_id = %experiment.experiment_id,
                    experiment_version_id = %experiment.id,
                    "Experiment duration expired"
                );

                self.admin_client
                    .complete_experiment(
                        experiment.experiment_id,
                        experiment.id,
                        "duration_expired",
                        None,
                    )
                    .await?;

                self.db_manager
                    .complete_experiment_version(experiment.id, "duration_expired")
                    .await?;

                return Ok(ProcessResult {
                    guardrail_triggered: false,
                    completed: true,
                    completion_reason: format!(
                        "duration_expired|timestamp={}|duration_sec={}",
                        now.to_rfc3339(),
                        experiment.duration_seconds
                    ),
                });
            }
        }

        if let Some(compiled_dsl) = &experiment.guardrail_dsl_compiled {
            if let Some(frequency_sec) = experiment.guardrail_check_frequency_sec {
                let last_check = self
                    .db_manager
                    .get_last_guardrail_check(experiment.id)
                    .await
                    .unwrap_or(None);

                let should_check = match last_check {
                    Some(last) => (now - last).num_seconds() >= frequency_sec as i64,
                    None => true,
                };

                if should_check {
                    let guardrail_result = self.check_guardrail(experiment, compiled_dsl).await?;

                    self.db_manager
                        .update_last_guardrail_check(experiment.id, now)
                        .await?;

                    if guardrail_result.triggered {
                        info!(
                            event = "guardrail_breach",
                            experiment_id = %experiment.experiment_id,
                            experiment_version_id = %experiment.id,
                            metric_value = guardrail_result.actual_value,
                            threshold = guardrail_result.threshold_value,
                            "Guardrail threshold breached"
                        );

                        let intermediate_details: Vec<String> = guardrail_result
                            .intermediate_values
                            .iter()
                            .map(|iv| {
                                format!(
                                    "{}({})={:.4}[n={}]",
                                    iv.function_name, iv.metric_name, iv.value, iv.sample_size
                                )
                            })
                            .collect();

                        let completion_reason = format!(
                            "guardrail_triggered|timestamp={}|metric_id={}|threshold={:.4}|actual={:.4}|window_sec={}|metrics=[{}]",
                            now.to_rfc3339(),
                            guardrail_result.metric_id,
                            guardrail_result.threshold_value,
                            guardrail_result.actual_value,
                            guardrail_result.window_sec,
                            intermediate_details.join(", ")
                        );

                        self.admin_client
                            .complete_experiment(
                                experiment.experiment_id,
                                experiment.id,
                                &format!("guardrail_triggered ({})", completion_reason),
                                Some(guardrail_result.clone()),
                            )
                            .await?;

                        self.db_manager
                            .log_guardrail_trigger(
                                experiment.id,
                                guardrail_result.metric_id,
                                guardrail_result.threshold_value,
                                guardrail_result.actual_value,
                                guardrail_result.window_sec,
                                "pause".to_string(),
                            )
                            .await?;

                        self.db_manager
                            .pause_experiment_version(experiment.id, "guardrail_triggered")
                            .await?;

                        return Ok(ProcessResult {
                            guardrail_triggered: true,
                            completed: true,
                            completion_reason,
                        });
                    }
                }
            }
        }

        Ok(ProcessResult {
            guardrail_triggered: false,
            completed: false,
            completion_reason: String::new(),
        })
    }

    async fn check_guardrail(
        &self,
        experiment: &ExperimentVersion,
        compiled_dsl: &str,
    ) -> Result<GuardrailResult> {
        let variants = self
            .db_manager
            .get_experiment_variants(experiment.id)
            .await
            .context("Failed to get experiment variants")?;

        let variant_ids: Vec<String> = variants.iter().map(|v| v.id.clone().to_string()).collect();

        let request = GuardrailExecuteRequest {
            compiled_guardrail_base64: compiled_dsl.to_string(),
            experiment_id: experiment.experiment_id.to_string(),
            variants_ids: variant_ids,
        };

        let mut dsl_client = self.dsl_client.lock().await;

        let response = dsl_client
            .execute_guardrail(request)
            .await
            .context("Failed to execute guardrail on DSL service")?;

        if response.status != MetricOperationStatus::Success as i32 {
            warn!(
                event = "dsl_guardrail_non_success",
                status = ?response.status(),
                "DSL service returned non-success status"
            );
        }

        if response.triggered {
            let intermediate_values: Vec<IntermediateValue> = response
                .intermediate_values
                .iter()
                .map(|iv| IntermediateValue {
                    function_name: iv.function_name.clone(),
                    metric_name: iv.metric_name.clone(),
                    window: iv.window.clone(),
                    value: iv.value,
                    sample_size: iv.sample_size,
                })
                .collect();

            let actual_value = intermediate_values
                .first()
                .map(|iv| iv.value)
                .unwrap_or(0.0);

            Ok(GuardrailResult {
                triggered: true,
                metric_id: experiment.metric_ids.first().copied().unwrap_or_default(),
                threshold_value: 0.0,
                actual_value,
                window_sec: experiment.guardrail_window_sec.unwrap_or(600),
                intermediate_values,
            })
        } else {
            Ok(GuardrailResult {
                triggered: false,
                metric_id: experiment.metric_ids.first().copied().unwrap_or_default(),
                threshold_value: 0.0,
                actual_value: 0.0,
                window_sec: experiment.guardrail_window_sec.unwrap_or(600),
                intermediate_values: vec![],
            })
        }
    }
}
