use crate::grpc::proto::dsl::{
    GuardrailExecuteRequest, GuardrailExecuteResponse, MetricOperationStatus,
    dsl_service_client::DslServiceClient,
};
use anyhow::{Context, Result};
use tonic::transport::Channel;
use tracing::{debug, error, info};

#[derive(Debug, Clone)]
pub struct DslClient {
    client: DslServiceClient<Channel>,
}

impl DslClient {
    pub async fn new(dsl_service_url: &str) -> Result<Self> {
        info!(
            event = "dsl_client_creating",
            url = %dsl_service_url,
            "Creating DSL gRPC client"
        );

        let channel = Channel::from_shared(dsl_service_url.to_string())
            .context("Failed to parse DSL service URL")?
            .connect()
            .await
            .context("Failed to connect to DSL service")?;

        let client = DslServiceClient::new(channel);

        info!(
            event = "dsl_client_created",
            "DSL gRPC client created successfully"
        );

        Ok(Self { client })
    }

    pub async fn execute_guardrail(
        &mut self,
        request: GuardrailExecuteRequest,
    ) -> Result<GuardrailExecuteResponse> {
        debug!(
            event = "dsl_execute_guardrail",
            experiment_id = %request.experiment_id,
            variants_count = request.variants_ids.len(),
            "Executing guardrail check via DSL service"
        );

        let mut client = self.client.clone();

        let response = client
            .execute_guardrail(request)
            .await
            .context("Failed to execute guardrail on DSL service")?
            .into_inner();

        if response.status == MetricOperationStatus::Success as i32 {
            debug!(
                event = "dsl_execute_guardrail_success",
                triggered = response.triggered,
                intermediate_values_count = response.intermediate_values.len(),
                "Guardrail execution completed"
            );
        } else {
            error!(
                event = "dsl_execute_guardrail_error",
                status = ?response.status(),
                errors_count = response.errors.len(),
                "Guardrail execution failed"
            );
            for err in &response.errors {
                error!(
                    error_code = %err.code,
                    error_message = %err.message,
                    "DSL compilation error"
                );
            }
        }

        Ok(response)
    }
}
