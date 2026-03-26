use crate::db::DatabaseManager;
use crate::grpc::DslClient;
use crate::worker::admin_client::AdminClient;
use crate::{config::Config, worker::executor::ExperimentExecutor};
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::Mutex;
use tokio::time::sleep;
use tracing::{error, info};

pub struct Worker {
    config: Config,
    db_manager: Arc<DatabaseManager>,
    dsl_client: Arc<Mutex<DslClient>>,
    admin_client: Arc<AdminClient>,
    last_loop_timestamp: Arc<Mutex<chrono::DateTime<chrono::Utc>>>,
    experiments_processed: Arc<Mutex<u64>>,
    guardrail_triggers: Arc<Mutex<u64>>,
    errors_count: Arc<Mutex<u64>>,
}

impl Worker {
    pub fn new(
        config: Config,
        db_manager: Arc<DatabaseManager>,
        dsl_client: Arc<Mutex<DslClient>>,
        admin_client: Arc<AdminClient>,
    ) -> Self {
        Self {
            config,
            db_manager,
            dsl_client,
            admin_client,
            last_loop_timestamp: Arc::new(Mutex::new(chrono::Utc::now())),
            experiments_processed: Arc::new(Mutex::new(0)),
            guardrail_triggers: Arc::new(Mutex::new(0)),
            errors_count: Arc::new(Mutex::new(0)),
        }
    }

    pub async fn run(&self) -> Result<(), Box<dyn std::error::Error + Send + Sync>> {
        info!(event = "worker_started", "Guardrail Monitor Worker started");

        loop {
            let _loop_start = chrono::Utc::now();

            match self.run_loop().await {
                Ok(_) => {
                    *self.last_loop_timestamp.lock().await = chrono::Utc::now();
                    *self.experiments_processed.lock().await += 1;
                }
                Err(e) => {
                    error!(event = "worker_loop_error", error = %e, "Worker loop failed");
                    *self.errors_count.lock().await += 1;
                }
            }

            let sleep_duration = Duration::from_secs(self.config.worker_check_interval_sec);
            sleep(sleep_duration).await;
        }
    }

    async fn run_loop(&self) -> Result<(), Box<dyn std::error::Error + Send + Sync>> {
        let experiments = self.db_manager.get_running_experiments().await?;

        let rollouts = self.db_manager.get_active_rollouts().await?;

        info!(
            event = "worker_loop_started",
            experiments_count = experiments.len(),
            rollouts_count = rollouts.len(),
            "Starting worker loop"
        );

        let executor = ExperimentExecutor::new(
            self.db_manager.clone(),
            self.dsl_client.clone(),
            self.admin_client.clone(),
        );

        for experiment in experiments {
            match executor.process_experiment(&experiment).await {
                Ok(result) => {
                    if result.guardrail_triggered {
                        *self.guardrail_triggers.lock().await += 1;
                        info!(
                            event = "guardrail_triggered",
                            experiment_id = %experiment.id,
                            experiment_version_id = %experiment.id,
                            "Guardrail triggered for experiment"
                        );
                    }
                    if result.completed {
                        info!(
                            event = "experiment_completed",
                            experiment_id = %experiment.id,
                            experiment_version_id = %experiment.id,
                            reason = %result.completion_reason,
                            "Experiment completed"
                        );
                    }
                }
                Err(e) => {
                    error!(
                        event = "experiment_process_error",
                        experiment_id = %experiment.id,
                        error = %e,
                        "Failed to process experiment"
                    );
                }
            }
        }

        for rollout in rollouts {
            match executor.process_rollout(&rollout).await {
                Ok(result) => {
                    if result.guardrail_triggered {
                        *self.guardrail_triggers.lock().await += 1;
                        info!(
                            event = "rollout_guardrail_triggered",
                            rollout_id = %rollout.id,
                            experiment_id = %rollout.experiment_id,
                            "Guardrail triggered for rollout"
                        );
                    }
                }
                Err(e) => {
                    error!(
                        event = "rollout_process_error",
                        rollout_id = %rollout.id,
                        error = %e,
                        "Failed to process rollout"
                    );
                }
            }
        }

        Ok(())
    }

    pub async fn get_last_loop_timestamp(&self) -> chrono::DateTime<chrono::Utc> {
        *self.last_loop_timestamp.lock().await
    }

    pub async fn get_metrics(&self) -> WorkerMetrics {
        WorkerMetrics {
            experiments_processed: *self.experiments_processed.lock().await,
            guardrail_triggers: *self.guardrail_triggers.lock().await,
            errors_count: *self.errors_count.lock().await,
        }
    }
}

#[derive(Debug, Clone)]
pub struct WorkerMetrics {
    pub experiments_processed: u64,
    pub guardrail_triggers: u64,
    pub errors_count: u64,
}
