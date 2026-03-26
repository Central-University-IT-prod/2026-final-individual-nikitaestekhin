mod config;
mod executor;
mod parser;
mod repository;
mod serde;
mod server;
mod service;

use config::Config;
use repository::metric_repository::MetricRepository;
use server::dsl::DslServiceImpl;
use server::proto::proto::dsl_service_server::DslServiceServer;
use service::guardrail_compiler::GuardrailCompiler;

use std::sync::Arc;
use tokio::signal;
use tokio::sync::watch;
use tracing::{Level, info};
use tracing_subscriber::FmtSubscriber;

use crate::executor::MetricExecutor;

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    let config = Config::from_env()?;

    let log_level = config.log_level.parse::<Level>().unwrap_or(Level::INFO);
    let subscriber = FmtSubscriber::builder()
        .with_max_level(log_level)
        .with_target(true)
        .with_thread_ids(true)
        .with_thread_names(true)
        .finish();
    tracing::subscriber::set_global_default(subscriber)?;

    info!(
        event = "config_loaded",
        grpc_addr = %config.grpc_addr,
        log_level = %config.log_level,
        has_postgres = !config.postgres_dsn.is_empty(),
        has_clickhouse = !config.clickhouse_url.is_empty(),
        "Configuration loaded successfully"
    );

    info!(event = "postgres_connecting", "Connecting to PostgreSQL...");
    let pg_pool = sqlx::PgPool::connect(&config.postgres_dsn)
        .await
        .expect("Failed to create PostgreSQL pool");
    let pg_pool = Arc::new(pg_pool);
    info!(
        event = "postgres_connected",
        "PostgreSQL connection established"
    );

    let ch_client = clickhouse::Client::default()
        .with_url(&config.clickhouse_url)
        .with_user(&config.clickhouse_user)
        .with_password(&config.clickhouse_password)
        .with_database(&config.clickhouse_db);
    info!(
        event = "clickhouse_connected",
        url = %config.clickhouse_url,
        db = %config.clickhouse_db,
        "ClickHouse client initialized"
    );

    let metric_repo = Arc::new(MetricRepository::new(pg_pool.clone()));
    let guardrail_compiler = Arc::new(GuardrailCompiler::new(metric_repo));

    let metric_executor = Arc::new(MetricExecutor::new(ch_client, 1000));

    let dsl_service = DslServiceImpl::new(guardrail_compiler, metric_executor);

    let (health_reporter, health_service) = tonic_health::server::health_reporter();
    health_reporter
        .set_serving::<DslServiceServer<DslServiceImpl>>()
        .await;

    let (_tx, mut shutdown_rx) = watch::channel(false);

    let addr = config.grpc_addr.parse::<std::net::SocketAddr>()?;
    info!(event = "server_starting", addr = %addr, "gRPC server starting");

    let server = tonic::transport::Server::builder()
        .add_service(health_service)
        .add_service(DslServiceServer::new(dsl_service));

    let shutdown_signal = async {
        let ctrl_c = async {
            signal::ctrl_c()
                .await
                .expect("failed to install Ctrl+C handler");
        };

        #[cfg(unix)]
        let terminate = async {
            signal::unix::signal(signal::unix::SignalKind::terminate())
                .expect("failed to install signal handler")
                .recv()
                .await;
        };

        #[cfg(not(unix))]
        let terminate = std::future::pending::<()>();

        tokio::select! {
            _ = ctrl_c => {
                info!(event = "shutdown_signal", signal = "Ctrl+C");
            }
            _ = terminate => {
                info!(event = "shutdown_signal", signal = "SIGTERM");
            }
            _ = shutdown_rx.changed() => {
                info!(event = "shutdown_signal", signal = "channel");
            }
        }
    };

    server.serve_with_shutdown(addr, shutdown_signal).await?;

    info!(event = "server_shutdown", "Shutting down gracefully...");
    pg_pool.close().await;
    info!(event = "postgres_pool_closed", "PostgreSQL pool closed");

    Ok(())
}
