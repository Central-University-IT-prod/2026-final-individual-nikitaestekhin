mod config;
mod db;
mod grpc;
mod worker;

use config::Config;
use sqlx::postgres::PgPoolOptions;
use std::sync::Arc;
use tokio::signal;
use tokio::sync::Mutex;
use tokio::sync::watch;
use tracing::{Level, info};
use tracing_subscriber::FmtSubscriber;

use crate::{db::DatabaseManager, grpc::DslClient};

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
        log_level = %config.log_level,
        has_postgres = !config.postgres_dsn.is_empty(),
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

    info!(event = "dsl_connecting", dsl_url = %config.dsl_service_url, "Connecting to DSL service...");
    let dsl_client = Arc::new(Mutex::new(DslClient::new(&config.dsl_service_url).await?));
    info!(event = "dsl_connected", "DSL service client initialized");

    let db_manager = Arc::new(DatabaseManager::new((*pg_pool).clone()));

    run_worker(config, db_manager, dsl_client, pg_pool).await?;

    Ok(())
}

async fn run_worker(
    config: Config,
    db_manager: Arc<DatabaseManager>,
    dsl_client: Arc<Mutex<DslClient>>,
    pg_pool: Arc<sqlx::PgPool>,
) -> Result<(), Box<dyn std::error::Error>> {
    use worker::{Worker, WorkerHealthServer};

    info!(
        event = "worker_initializing",
        "Initializing Guardrail Monitor Worker..."
    );

    let admin_client = Arc::new(worker::AdminClient::new(
        &config.admin_server_url,
        &config.admin_api_key,
    ));

    let worker = Arc::new(Worker::new(
        config.clone(),
        db_manager,
        dsl_client,
        admin_client,
    ));

    let health_server = WorkerHealthServer::new(config.worker_health_port, worker.clone());

    let (_tx, shutdown_rx) = watch::channel(false);

    tokio::select! {
        result = worker.run() => {
            if let Err(e) = result {
                tracing::error!(event = "worker_error", error = %e, "Worker failed");
            }
        }
        result = health_server.run(create_shutdown_signal(shutdown_rx)) => {
            if let Err(e) = result {
                tracing::error!(event = "health_server_error", error = %e, "Health server failed");
            }
        }
    }

    info!(
        event = "worker_shutdown",
        "Worker shutting down gracefully..."
    );
    pg_pool.close().await;
    info!(event = "postgres_pool_closed", "PostgreSQL pool closed");

    Ok(())
}

async fn create_shutdown_signal(mut shutdown_rx: watch::Receiver<bool>) {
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
}
