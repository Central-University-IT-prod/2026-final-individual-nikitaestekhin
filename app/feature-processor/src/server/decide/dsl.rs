use anyhow::{Context, Result};
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::RwLock;
use tonic::transport::{Channel, Endpoint};
use tracing::{debug, error, info, warn};

use crate::server::proto::dsl::{
    TargetingExecuteRequest, TargetingResult, dsl_service_client::DslServiceClient,
};

#[derive(Clone)]
pub struct DslClient {
    client: Arc<RwLock<Option<DslServiceClient<Channel>>>>,
    dsl_service_url: String,
}

impl DslClient {
    pub async fn new(dsl_service_url: &str) -> Result<Self> {
        let client = Self::create_client(dsl_service_url, 5).await;

        if client.is_ok() {
            info!(dsl_service_url = %dsl_service_url, "DSL service client connected");
        } else {
            warn!(dsl_service_url = %dsl_service_url, "DSL service client connection failed, will retry on demand");
        }

        Ok(Self {
            client: Arc::new(RwLock::new(client.ok())),
            dsl_service_url: dsl_service_url.to_string(),
        })
    }

    /// Создаёт gRPC подключение к DSL сервису
    async fn create_client(url: &str, timeout_secs: u64) -> Result<DslServiceClient<Channel>> {
        let endpoint = Endpoint::from_shared(url.to_string())
            .context("Invalid DSL service URL")?
            .timeout(Duration::from_secs(timeout_secs))
            .connect_lazy();

        let client = DslServiceClient::new(endpoint);
        Ok(client)
    }

    /// Пытается получить клиент, при необходимости переподключается
    async fn get_client(&self) -> Option<DslServiceClient<Channel>> {
        // Проверяем существующее подключение
        {
            let client_guard = self.client.read().await;
            if client_guard.is_some() {
                return client_guard.clone();
            }
        }

        // Пытаемся переподключиться
        info!(dsl_service_url = %self.dsl_service_url, "Attempting to reconnect to DSL service");
        match Self::create_client(&self.dsl_service_url, 5).await {
            Ok(client) => {
                let mut client_guard = self.client.write().await;
                *client_guard = Some(client.clone());
                info!("DSL service reconnected successfully");
                Some(client)
            }
            Err(e) => {
                error!(error = %e, "Failed to reconnect to DSL service");
                None
            }
        }
    }

    /// Вычисляет DSL выражение таргетинга
    ///
    /// # Arguments
    /// * `compiled_dsl` - Скомпилированное DSL выражение из БД (base64 или raw DSL)
    /// * `attributes` - Атрибуты пользователя для проверки условий
    ///
    /// # Returns
    /// * `Ok(true)` - Пользователь проходит таргетинг
    /// * `Ok(false)` - Пользователь не проходит таргетинг
    /// * `Err` - Ошибка вычисления (fallback зависит от конфигурации)
    pub async fn evaluate(&self, compiled_dsl: Option<&str>, attributes: &String) -> Result<bool> {
        // Если DSL не задан - все пользователи проходят
        let dsl = match compiled_dsl {
            Some(d) if !d.is_empty() => d,
            _ => {
                debug!("No targeting DSL, allowing all users");
                return Ok(true);
            }
        };

        // Пытаемся получить клиент
        let mut client = match self.get_client().await {
            Some(c) => c,
            None => {
                warn!("DSL service unavailable, using fallback policy");
                return Err(anyhow::anyhow!(
                    "DSL service unavailable and fallback is restrictive"
                ));
            }
        };

        // Создаём запрос
        let request = tonic::Request::new(TargetingExecuteRequest {
            dsl: dsl.to_string(),
            data: attributes.clone(),
        });

        // Выполняем запрос
        match client.execute_targeting(request).await {
            Ok(response) => {
                let result: TargetingResult = response.into_inner();
                debug!(dsl = %dsl, result = %result.result, "DSL targeting evaluated");
                Ok(result.result)
            }
            Err(e) => {
                error!(error = %e, "DSL service request failed");
                // Fallback при ошибке запроса
                Err(anyhow::anyhow!("DSL evaluation failed: {}", e))
            }
        }
    }
}

impl Default for DslClient {
    fn default() -> Self {
        Self {
            client: Arc::new(RwLock::new(None)),
            dsl_service_url: String::new(),
        }
    }
}
