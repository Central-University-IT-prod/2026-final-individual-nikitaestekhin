from contextlib import asynccontextmanager
from typing import AsyncGenerator

from fastapi import FastAPI

from app.api.routes import router
from app.config import settings
from app.middleware.auth import AuthMiddleware
from app.services.db_client import DatabaseClient

_db_client: DatabaseClient | None = None


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncGenerator[None, None]:
    """Application lifespan handler for startup and shutdown."""
    global _db_client

    _db_client = DatabaseClient(settings.database_url)
    await _db_client.connect()

    yield

    if _db_client:
        await _db_client.disconnect()


app = FastAPI(
    title="Visualization Service",
    description="API for generating charts and metrics for A/B testing platform",
    version="1.0.0",
    lifespan=lifespan,
)

app.include_router(router)


@app.get("/health")
async def health_check():
    """Health check endpoint."""
    return {"status": "healthy"}
