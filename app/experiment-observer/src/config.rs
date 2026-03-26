use anyhow::{Context, Result};

#[derive(Debug, Clone)]
pub struct Config {
    pub postgres_dsn: String,
    pub log_level: String,
    pub dsl_service_url: String,
    pub worker_check_interval_sec: u64,
    pub admin_server_url: String,
    pub admin_api_key: String,
    pub worker_health_port: u16,
}

impl Config {
    pub fn from_env() -> Result<Self> {
        Ok(Self {
            log_level: std::env::var("LOG_LEVEL").unwrap_or_else(|_| "INFO".to_string()),
            postgres_dsn: std::env::var("POSTGRES_DSN")
                .context("POSTGRES_DSN environment variable is required")?,
            dsl_service_url: std::env::var("DSL_SERVICE_URL")
                .unwrap_or_else(|_| "http://localhost:9051".to_string()),
            worker_check_interval_sec: std::env::var("WORKER_CHECK_INTERVAL_SEC")
                .unwrap_or_else(|_| "5".to_string())
                .parse()
                .unwrap_or(60),
            admin_server_url: std::env::var("ADMIN_SERVER_URL")
                .unwrap_or_else(|_| "http://localhost:8080".to_string()),
            admin_api_key: std::env::var("ADMIN_API_KEY")
                .context("ADMIN_API_KEY environment variable is required for worker")?,
            worker_health_port: std::env::var("WORKER_HEALTH_PORT")
                .unwrap_or_else(|_| "8080".to_string())
                .parse()
                .unwrap_or(8080),
        })
    }
}
