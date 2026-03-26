use anyhow::{Context, Result};

#[derive(Debug, Clone)]
pub struct Config {
    pub grpc_addr: String,
    pub postgres_dsn: String,
    pub log_level: String,
    pub clickhouse_url: String,
    pub clickhouse_user: String,
    pub clickhouse_password: String,
    pub clickhouse_db: String,
}

impl Config {
    pub fn from_env() -> Result<Self> {
        Ok(Self {
            grpc_addr: std::env::var("GRPC_ADDR").unwrap_or_else(|_| "0.0.0.0:50051".to_string()),
            log_level: std::env::var("LOG_LEVEL").unwrap_or_else(|_| "INFO".to_string()),
            postgres_dsn: std::env::var("POSTGRES_DSN")
                .context("POSTGRES_DSN environment variable is required")?,
            clickhouse_url: std::env::var("CLICKHOUSE_URL")
                .context("CLICKHOUSE_URL environment variable is required")?,
            clickhouse_user: std::env::var("CLICKHOUSE_USER")
                .context("CLICKHOUSE_USER environment variable is required")?,
            clickhouse_password: std::env::var("CLICKHOUSE_PASSWORD")
                .context("CLICKHOUSE_PASSWORD environment variable is required")?,
            clickhouse_db: std::env::var("CLICKHOUSE_DB")
                .context("CLICKHOUSE_DB environment variable is required")?,
        })
    }
}
