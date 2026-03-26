use crate::worker::scheduler::Worker;
use axum::{Json, Router, routing::get};
use std::sync::Arc;
use tokio::net::TcpListener;
use tracing::info;

pub struct WorkerHealthServer {
    port: u16,
    worker: Arc<Worker>,
}

impl WorkerHealthServer {
    pub fn new(port: u16, worker: Arc<Worker>) -> Self {
        Self { port, worker }
    }

    pub async fn run(
        self,
        shutdown_signal: impl std::future::Future<Output = ()> + Send + 'static,
    ) -> Result<(), Box<dyn std::error::Error + Send + Sync>> {
        let worker_health = self.worker.clone();
        let worker_ready = self.worker.clone();
        let worker_metrics = self.worker.clone();

        let app = Router::new()
            .route("/health", get(move || health_check(worker_health.clone())))
            .route("/ready", get(move || ready_check(worker_ready.clone())))
            .route("/metrics", get(move || metrics(worker_metrics.clone())));

        let addr = format!("0.0.0.0:{}", self.port);
        let listener = TcpListener::bind(&addr).await?;

        info!(event = "health_server_started", addr = %addr, "Health HTTP server started");

        axum::serve(listener, app)
            .with_graceful_shutdown(async {
                shutdown_signal.await;
                info!(
                    event = "health_server_shutdown",
                    "Health server shutting down"
                );
            })
            .await?;

        Ok(())
    }
}

async fn health_check(_worker: Arc<Worker>) -> Json<serde_json::Value> {
    Json(serde_json::json!({
        "status": "healthy",
        "timestamp": chrono::Utc::now().to_rfc3339()
    }))
}

async fn ready_check(worker: Arc<Worker>) -> (axum::http::StatusCode, Json<serde_json::Value>) {
    let last_loop = worker.get_last_loop_timestamp().await;
    let now = chrono::Utc::now();
    let elapsed = (now - last_loop).num_seconds();

    if elapsed < 300 {
        (
            axum::http::StatusCode::OK,
            Json(serde_json::json!({
                "status": "ready",
                "last_loop_seconds_ago": elapsed
            })),
        )
    } else {
        (
            axum::http::StatusCode::SERVICE_UNAVAILABLE,
            Json(serde_json::json!({
                "status": "not_ready",
                "last_loop_seconds_ago": elapsed,
                "reason": "Worker loop not running recently"
            })),
        )
    }
}

async fn metrics(worker: Arc<Worker>) -> Json<serde_json::Value> {
    let metrics = worker.get_metrics().await;
    Json(serde_json::json!({
        "experiments_processed": metrics.experiments_processed,
        "guardrail_triggers": metrics.guardrail_triggers,
        "errors_count": metrics.errors_count,
        "timestamp": chrono::Utc::now().to_rfc3339()
    }))
}
