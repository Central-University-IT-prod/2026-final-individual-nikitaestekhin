use anyhow::{Context, Result};

#[derive(Debug, Clone)]
pub struct Config {
    pub grpc_addr: String,
    pub postgres_dsn: String,
    pub log_level: String,
    pub redis_url: String,
    pub cooldown_seconds: u64,
    pub max_active_experiments_per_subject: u32,
    pub dsl_service_url: String,
}

impl Config {
    pub fn from_env() -> Result<Self> {
        Ok(Self {
            grpc_addr: std::env::var("GRPC_ADDR").unwrap_or_else(|_| "0.0.0.0:50051".to_string()),
            log_level: std::env::var("LOG_LEVEL").unwrap_or_else(|_| "INFO".to_string()),
            postgres_dsn: std::env::var("POSTGRES_DSN")
                .context("POSTGRES_DSN environment variable is required")?,
            redis_url: std::env::var("REDIS_URL")
                .unwrap_or_else(|_| "redis://localhost:6379".to_string()),
            cooldown_seconds: std::env::var("COOLDOWN_SECONDS")
                .unwrap_or_else(|_| "806400".to_string()) // Week
                .parse()
                .unwrap_or(86400),
            dsl_service_url: std::env::var("DSL_SERVICE_URL")
                .unwrap_or_else(|_| "http://localhost:9051".to_string()),
            max_active_experiments_per_subject: std::env::var("MAX_ACTIVE_EXPERIMENTS_PER_SUBJECT")
                .unwrap_or_else(|_| "5".to_string())
                .parse()
                .unwrap_or(5),
        })
    }
}
