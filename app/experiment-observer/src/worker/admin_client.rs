use crate::worker::executor::GuardrailResult;
use anyhow::{Context, Result};
use reqwest::Client;
use serde::Serialize;
use tracing::{error, info};

#[derive(Debug, Clone)]
pub struct AdminClient {
    client: Client,
    base_url: String,
    api_key: String,
}

#[derive(Serialize)]
struct CompleteExperimentRequest {
    comment: Option<String>,
    reason: String,
    experiment_version_id: String,
    guardrail_data: Option<GuardrailData>,
    decision: String,
}

#[derive(Serialize)]
struct GuardrailData {
    metric_id: String,
    threshold_value: f64,
    actual_value: f64,
    window_sec: i32,
}

impl AdminClient {
    pub fn new(base_url: &str, api_key: &str) -> Self {
        Self {
            client: Client::new(),
            base_url: base_url.trim_end_matches('/').to_string(),
            api_key: api_key.to_string(),
        }
    }

    pub async fn complete_experiment(
        &self,
        experiment_id: uuid::Uuid,
        experiment_version_id: uuid::Uuid,
        reason: &str,
        guardrail_result: Option<GuardrailResult>,
    ) -> Result<()> {
        let url = format!(
            "{}/api/v1/experiments/{}/complete-auto",
            self.base_url, experiment_id
        );

        let guardrail_data = guardrail_result.map(|gr| GuardrailData {
            metric_id: gr.metric_id.to_string(),
            threshold_value: gr.threshold_value,
            actual_value: gr.actual_value,
            window_sec: gr.window_sec,
        });

        let request = CompleteExperimentRequest {
            comment: Some(format!("Auto-completed: {}", reason)),
            reason: reason.to_string(),
            experiment_version_id: experiment_version_id.to_string(),
            guardrail_data,
            decision: if reason == "guardrail_triggered" {
                "rollback".to_string()
            } else {
                "no_effect".to_string()
            },
        };

        let response = self
            .client
            .post(&url)
            .header("X-API-Token", self.api_key.clone())
            .header("Content-Type", "application/json")
            .json(&request)
            .send()
            .await
            .context("Failed to send request to admin server")?;

        if response.status().is_success() {
            info!(
                event = "admin_api_success",
                experiment_id = %experiment_id,
                reason = reason,
                "Admin API call succeeded"
            );
            Ok(())
        } else {
            let status = response.status();
            let body = response.text().await.unwrap_or_default();
            error!(
                event = "admin_api_error",
                experiment_id = %experiment_id,
                status = %status,
                body = %body,
                "Admin API call failed"
            );
            Err(anyhow::anyhow!("Admin API error: {} - {}", status, body))
        }
    }
}
