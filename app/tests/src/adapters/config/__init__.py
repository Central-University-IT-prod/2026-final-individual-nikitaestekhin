from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        case_sensitive=False,
        extra="ignore",
    )

    api_base_url: str = "http://localhost:80"
    api_timeout: float = 5.0

    grpc_host: str = "localhost"
    grpc_port: int = 80
    grpc_timeout: float = 5.0

    test_password: str = "tester123"
    default_audience_percentage: int = 100

    admin_email: str = "tester@test.com"
    admin_username: str = "tester"
    admin_password: str = "tester123"

    @property
    def grpc_target(self) -> str:
        return f"{self.grpc_host}:{self.grpc_port}"


@lru_cache
def get_settings() -> Settings:
    return Settings()
