use crate::events::{
    clickhouse_writer,
    schema_cache::SchemaCache,
    validator::validate_event,
    metrics::EventMetricsRecorder,
};
use crate::server::proto::proto::{
    CreateEventBatchRequest,
    CreateEventBatchResponse,
    CreateEventRequest,
    CreateEventResponse,
    EventValidationError,
    event_ingestion_service_server::EventIngestionService,
};
use std::collections::HashMap;
use std::sync::Arc;
use tonic::{Request, Response, Status};
use tracing::{info, warn, error};

pub struct EventIngestionServiceImpl {
    schema_cache: Arc<SchemaCache>,
    ch_client: Arc<clickhouse::Client>,
    metrics_recorder: Arc<EventMetricsRecorder>,
}

impl EventIngestionServiceImpl {
    pub fn new(
        schema_cache: Arc<SchemaCache>,
        ch_client: Arc<clickhouse::Client>,
        metrics_recorder: Arc<EventMetricsRecorder>,
    ) -> Self {
        Self {
            schema_cache,
            ch_client,
            metrics_recorder,
        }
    }
}

#[tonic::async_trait]
impl EventIngestionService for EventIngestionServiceImpl {
    async fn create_event(
        &self,
        request: Request<CreateEventRequest>,
    ) -> Result<Response<CreateEventResponse>, Status> {
        let req = request.into_inner();
        let experiment_id = req.experiment_id.clone();
        let event_type = req.event_type.clone();

        match validate_event(&req, &self.schema_cache).await {
            Ok(_) => {
                // Асинхронная запись метрики успеха
                let metrics_recorder = self.metrics_recorder.clone();
                let exp_id = experiment_id.clone();
                let evt_type = event_type.clone();

                tokio::spawn(async move {
                    if let Err(e) = metrics_recorder
                        .record_single_success(&exp_id, &evt_type)
                        .await
                    {
                        error!(
                            experiment_id = %exp_id,
                            event_type = %evt_type,
                            error = %e,
                            "Failed to record success metric"
                        );
                    }
                });

                // Асинхронная запись в ClickHouse
                let ch_client = self.ch_client.clone();
                let event = req.clone();
                tokio::spawn(async move {
                    if let Err(e) = clickhouse_writer::insert_single(&ch_client, &event).await {
                        tracing::error!(
                            event_id = %event.event_id,
                            error = %e,
                            "ClickHouse insert failed"
                        );
                    }
                });

                Ok(Response::new(CreateEventResponse {
                    success: true,
                    error: String::new(),
                }))
            }
            Err(e) => {
                // Асинхронная запись метрики ошибки
                let metrics_recorder = self.metrics_recorder.clone();
                let exp_id = experiment_id.clone();
                let evt_type = event_type.clone();

                tokio::spawn(async move {
                    if let Err(err) = metrics_recorder
                        .record_single_validation_error(&exp_id, &evt_type)
                        .await
                    {
                        error!(
                            experiment_id = %exp_id,
                            event_type = %evt_type,
                            error = %err,
                            "Failed to record validation error metric"
                        );
                    }
                });

                Ok(Response::new(CreateEventResponse {
                    success: false,
                    error: e,
                }))
            }
        }
    }

    async fn create_event_batch(
        &self,
        request: Request<CreateEventBatchRequest>,
    ) -> Result<Response<CreateEventBatchResponse>, Status> {
        let start = std::time::Instant::now();
        let batch = request.into_inner();
        let total_count = batch.events.len() as i32;

        // Агрегация метрик по (experiment_id, event_type)
        let mut metrics_map: HashMap<(String, String), (i32, i32)> = HashMap::new();

        let validation_futures: Vec<_> = batch
            .events
            .iter()
            .map(|e| validate_event(e, &self.schema_cache))
            .collect();

        let results = futures::future::join_all(validation_futures).await;

        let mut valid_events = Vec::new();
        let mut errors = Vec::new();

        for (event, result) in batch.events.into_iter().zip(results) {
            let key = (event.experiment_id.clone(), event.event_type.clone());

            match result {
                Ok(_) => {
                    valid_events.push(event.clone());
                    let entry = metrics_map.entry(key).or_insert((0, 0));
                    entry.0 += 1;
                }
                Err(reason) => {
                    let entry = metrics_map.entry(key).or_insert((0, 0));
                    entry.1 += 1;
                    errors.push(EventValidationError {
                        event_id: event.event_id.clone(),
                        event_type: event.event_type.clone(),
                        reason,
                        field_path: String::new(),
                    });
                }
            }
        }

        let valid_count = valid_events.len() as i32;
        let invalid_count = errors.len() as i32;

        // Асинхронная запись в ClickHouse
        if !valid_events.is_empty() {
            let ch_client = self.ch_client.clone();
            let events = valid_events.clone();
            tokio::spawn(async move {
                if let Err(e) = clickhouse_writer::insert_batch(&ch_client, &events).await {
                    tracing::error!(
                        batch_size = events.len(),
                        error = %e,
                        "Batch insert failed"
                    );
                }
            });
        }

        // Асинхронная запись метрик
        let metrics_recorder = self.metrics_recorder.clone();
        tokio::spawn(async move {
            for ((experiment_id, event_type), (success_count, error_count)) in metrics_map {
                if let Err(e) = metrics_recorder
                    .record_metrics(&experiment_id, &event_type, success_count, error_count)
                    .await
                {
                    error!(
                        experiment_id = %experiment_id,
                        event_type = %event_type,
                        error = %e,
                        "Failed to record batch metrics"
                    );
                }
            }
        });

        let duration_ms = start.elapsed().as_millis();
        info!(
            event = "batch_processed",
            total = total_count,
            valid = valid_count,
            invalid = invalid_count,
            duration_ms = duration_ms
        );

        if invalid_count > 0 {
            warn!(
                event = "validation_failures",
                count = invalid_count,
                sample_error = errors.first().map(|e| e.reason.as_str()).unwrap_or("")
            );
        }

        Ok(Response::new(CreateEventBatchResponse {
            total_count,
            valid_count,
            invalid_count,
            errors,
        }))
    }
}
