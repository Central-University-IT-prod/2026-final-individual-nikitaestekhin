use async_trait::async_trait;
use std::sync::Arc;
use tonic::{Request, Response, Status};
use tracing::{error, info};

use super::logic::DecisionLogic;
use crate::server::proto::decide::{
    FeatureValueRequest, FeatureValueResponse, FeatureValuesRequest, FeatureValuesResponse,
    decide_service_server::DecideService,
};

pub struct DecideServiceImpl {
    logic: Arc<DecisionLogic>,
}

impl DecideServiceImpl {
    pub fn new(logic: Arc<DecisionLogic>) -> Self {
        Self { logic }
    }
}

#[async_trait]
impl DecideService for DecideServiceImpl {
    async fn get_feature_value(
        &self,
        request: Request<FeatureValueRequest>,
    ) -> Result<Response<FeatureValueResponse>, Status> {
        let req = request.into_inner();

        info!(
            event = "get_feature_value",
            feature_key = %req.feature_key,
            subject_id = %req.subject_id,
            "Processing feature value request"
        );

        let internal_req = super::types::FeatureValueRequest {
            feature_key: req.feature_key,
            subject_id: req.subject_id,
            subject_attributes: req.subject_attributes,
        };

        let decision = self
            .logic
            .evaluate_feature(&internal_req)
            .await
            .map_err(|e| {
                error!(error = %e, "Failed to evaluate feature");
                Status::internal(format!("Evaluation error: {}", e))
            })?;

        let response = self.logic.decision_to_response(&decision);

        Ok(Response::new(FeatureValueResponse {
            value: response.value,
            variant_id: response.variant_id,
            experiment_id: response.experiment_id,
        }))
    }

    async fn get_feature_values(
        &self,
        request: Request<FeatureValuesRequest>,
    ) -> Result<Response<FeatureValuesResponse>, Status> {
        let req = request.into_inner();

        info!(
            event = "get_feature_values",
            subject_id = %req.subject_id,
            feature_count = req.features.len(),
            "Processing batch feature values request"
        );

        let mut feature_values = std::collections::HashMap::new();

        for feature_req in req.features {
            let internal_req = super::types::FeatureValueRequest {
                feature_key: feature_req.feature_key.clone(),
                subject_id: req.subject_id.clone(),
                subject_attributes: req.subject_attributes.clone(),
            };

            let decision = self.logic.evaluate_feature(&internal_req).await.map_err(|e| {
                error!(error = %e, feature_key = %feature_req.feature_key, "Failed to evaluate feature");
                Status::internal(format!("Evaluation error: {}", e))
            })?;

            let response = self.logic.decision_to_response(&decision);

            feature_values.insert(
                internal_req.feature_key,
                FeatureValueResponse {
                    value: response.value,
                    variant_id: response.variant_id,
                    experiment_id: response.experiment_id,
                },
            );
        }

        Ok(Response::new(FeatureValuesResponse { feature_values }))
    }
}
