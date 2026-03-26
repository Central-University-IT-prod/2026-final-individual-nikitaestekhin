mod config;
mod events;
mod server;

use config::Config;
use events::schema_cache::SchemaCache;
use server::admin::AdminServiceImpl;
use server::ingestion::EventIngestionServiceImpl;
use server::proto::proto::event_ingestion_service_server::EventIngestionServiceServer;
use server::proto::proto::schema_validation_service_server::SchemaValidationServiceServer;
use std::sync::Arc;
use tokio::signal;
use tokio::sync::watch;
use tracing::{Level, info};
use tracing_subscriber::FmtSubscriber;

use crate::events::metrics::EventMetricsRecorder;

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    let subscriber = FmtSubscriber::builder()
        .with_max_level(Level::INFO)
        .with_target(true)
        .with_thread_ids(true)
        .finish();
    tracing::subscriber::set_global_default(subscriber)?;

    let config = Config::from_env()?;
    info!("Configuration loaded successfully");

    let pg_pool = Arc::new(
        sqlx::PgPool::connect(&config.postgres_dsn)
            .await
            .expect("Failed to create PostgreSQL pool"),
    );
    info!("PostgreSQL pool created");

    let ch_client = Arc::new(
        clickhouse::Client::default()
            .with_url(&config.clickhouse_url)
            .with_user(&config.clickhouse_user)
            .with_password(&config.clickhouse_password)
            .with_database(&config.clickhouse_db),
    );
    info!("ClickHouse client created");

    let schema_cache = Arc::new(SchemaCache::new(pg_pool.clone(), config.schema_cache_ttl));

    let metrics_recorder = Arc::new(EventMetricsRecorder::new(pg_pool.clone()));

    schema_cache
        .initialize()
        .await
        .expect("Failed to initialize schema cache");
    info!("Schema cache initialized");

    let admin_service = AdminServiceImpl::default();
    let ingestion_service = EventIngestionServiceImpl::new(schema_cache, ch_client.clone(), metrics_recorder);

    let (health_reporter, health_service) = tonic_health::server::health_reporter();

    health_reporter
        .set_serving::<SchemaValidationServiceServer<AdminServiceImpl>>()
        .await;

    health_reporter
        .set_serving::<EventIngestionServiceServer<EventIngestionServiceImpl>>()
        .await;

    let (_tx, mut shutdown_rx) = watch::channel(false);

    let addr = config.grpc_addr.parse()?;
    info!("gRPC server starting on {}", addr);

    let server = tonic::transport::Server::builder()
        .add_service(health_service)
        .add_service(SchemaValidationServiceServer::new(admin_service))
        .add_service(EventIngestionServiceServer::new(ingestion_service));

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
            _ = ctrl_c => {info!("Received Ctrl+C");},
            _ = terminate => { info!("Received terminate signal");},
            _ = shutdown_rx.changed() => {  info!("Received shutdown request via channel");},
        }
    };

    server.serve_with_shutdown(addr, shutdown_signal).await?;

    info!("Server shutdown gracefully");
    Ok(())
}
