from pydantic_settings import BaseSettings, SettingsConfigDict


class DatabaseSettings(BaseSettings):
    model_config = SettingsConfigDict(case_sensitive=False)
    database_url: str


class RabbitMQSettings(BaseSettings):
    model_config = SettingsConfigDict(case_sensitive=False)
    rabbitmq_host: str = "localhost"
    rabbitmq_port: int = 5672
    rabbitmq_user: str = "notification_user"
    rabbitmq_password: str = "password"
    rabbitmq_vhost: str = "/"
    rabbitmq_queue: str = "ab.notifications.events"
    rabbitmq_exchange: str = "ab.notifications"

    @property
    def url(self) -> str:
        return (
            f"amqp://{self.rabbitmq_user}:{self.rabbitmq_password}"
            f"@{self.rabbitmq_host}:{self.rabbitmq_port}/{self.rabbitmq_vhost}"
        )


class RedisSettings(BaseSettings):
    model_config = SettingsConfigDict(case_sensitive=False)
    redis_host: str = "localhost"
    redis_port: int = 6379
    redis_password: str | None = None
    redis_db: int = 0

    @property
    def url(self) -> str:
        if self.redis_password:
            return f"redis://:{self.redis_password}@{self.redis_host}:{self.redis_port}/{self.redis_db}"
        return f"redis://{self.redis_host}:{self.redis_port}/{self.redis_db}"


class ServerSettings(BaseSettings):
    model_config = SettingsConfigDict(case_sensitive=False)
    host: str = "0.0.0.0"
    port: int = 8000


class TelegramSettings(BaseSettings):
    model_config = SettingsConfigDict(case_sensitive=False)
    telegram_bot_token: str
    telegram_api_url: str = "https://api.telegram.org"


class EmailSettings(BaseSettings):
    model_config = SettingsConfigDict(case_sensitive=False)
    smtp_host: str = "smtp.company.com"
    smtp_port: int = 587
    smtp_user: str = "notifications@ab-platform.com"
    smtp_password: str = "password"
    smtp_from_email: str = "notifications@ab-platform.com"
    smtp_from_name: str = "A/B Platform"
    smtp_use_tls: bool = True


class MonitoringSettings(BaseSettings):
    model_config = SettingsConfigDict(case_sensitive=False)
    log_level: str = "INFO"


class Settings(BaseSettings):
    model_config = SettingsConfigDict(case_sensitive=False)

    database: DatabaseSettings
    rabbitmq: RabbitMQSettings
    redis: RedisSettings
    server: ServerSettings
    telegram: TelegramSettings
    email: EmailSettings
    monitoring: MonitoringSettings


def load_settings() -> Settings:
    return Settings(
        database=DatabaseSettings(),
        rabbitmq=RabbitMQSettings(),
        redis=RedisSettings(),
        server=ServerSettings(),
        telegram=TelegramSettings(),
        email=EmailSettings(),
        monitoring=MonitoringSettings(),
    )
