mod config;
mod server;

use config::Config;
use server::proto::decide::decide_service_server::DecideServiceServer;
use server::{CacheManager, DatabaseManager, DecideServiceImpl, DecisionLogic, DslClient};

use sqlx::postgres::PgPoolOptions;
use std::sync::Arc;
use tokio::signal;
use tokio::sync::watch;
use tracing::{Level, info};
use tracing_subscriber::FmtSubscriber;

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
        has_redis = !config.redis_url.is_empty(),
        "Configuration loaded successfully"
    );

    info!(event = "postgres_connecting", "Connecting to PostgreSQL...");
    let pg_pool = PgPoolOptions::new()
        .max_connections(20)
        .connect(&config.postgres_dsn)
        .await
        .expect("Failed to create PostgreSQL pool");
    let pg_pool = Arc::new(pg_pool);
    info!(
        event = "postgres_connected",
        "PostgreSQL connection established"
    );

    info!(event = "redis_connecting", "Connecting to Redis...");
    let cache_manager = Arc::new(CacheManager::new(&config.redis_url).await?);
    cache_manager.test_connection().await?;
    info!(event = "redis_connected", "Redis connection established");

    info!(event = "dsl_connecting", dsl_url = %config.dsl_service_url, "Connecting to DSL service...");
    let dsl_client = Arc::new(DslClient::new(&config.dsl_service_url).await?);
    info!(event = "dsl_connected", "DSL service client initialized");

    let db_manager = Arc::new(DatabaseManager::new((*pg_pool).clone()));

    info!(
        event = "decide_service_initializing",
        "Initializing Decide Service..."
    );
    let decision_logic = Arc::new(DecisionLogic::new(
        config.clone(),
        db_manager,
        cache_manager.clone(),
        dsl_client,
    ));

    let decide_service = DecideServiceImpl::new(decision_logic);
    info!(event = "decide_service_ready", "Decide Service initialized");

    let (_health_reporter, health_service) = tonic_health::server::health_reporter();

    let (_tx, mut shutdown_rx) = watch::channel(false);

    let addr = config.grpc_addr.parse::<std::net::SocketAddr>()?;
    info!(event = "server_starting", addr = %addr, "gRPC server starting");

    let server = tonic::transport::Server::builder()
        .add_service(health_service)
        .add_service(DecideServiceServer::new(decide_service));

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
