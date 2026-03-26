import asyncio
import logging
from contextlib import asynccontextmanager
from typing import AsyncGenerator

import asyncpg
import redis.asyncio as redis
from fastapi import FastAPI
from starlette.responses import Response

from app.api.routes.health import router as health_router
from app.api.routes.metrics import get_metrics_response
from app.channels.factory import ChannelFactory
from app.config import Settings, load_settings
from app.core.logging import setup_logging
from app.db.connection import DatabaseConnection
from app.db.repositories import NotificationRepository
from app.workers.event_consumer import EventConsumer

logger = logging.getLogger(__name__)

_settings: Settings | None = None
_db: DatabaseConnection | None = None
_redis: redis.Redis | None = None
_consumer: EventConsumer | None = None
_channel_factory: ChannelFactory | None = None


def get_settings() -> Settings:
    global _settings
    if _settings is None:
        _settings = load_settings()
    return _settings


def get_db() -> DatabaseConnection:
    global _db
    if _db is None:
        _db = DatabaseConnection(get_settings().database)
    return _db


async def get_redis() -> redis.Redis:
    global _redis
    if _redis is None:
        settings = get_settings()
        _redis = redis.from_url(
            settings.redis.url,
            encoding="utf-8",
            decode_responses=False,
        )
    return _redis


async def check_dependencies() -> bool:
    settings = get_settings()

    try:
        conn = await asyncpg.connect(settings.database.database_url)
        await conn.close()
    except Exception:
        return False

    try:
        r = await get_redis()
        await r.ping()
    except Exception:
        return False

    return True


@asynccontextmanager
async def lifespan(_: FastAPI) -> AsyncGenerator[None, None]:
    settings = get_settings()

    setup_logging(settings.monitoring.log_level)

    db = get_db()
    await db.connect()
    logger.info("Database connection established")

    redis_client = await get_redis()
    await redis_client.ping()
    logger.info("Redis connection established")

    global _channel_factory, _consumer
    _channel_factory = ChannelFactory(
        telegram_settings=settings.telegram,
        email_settings=settings.email,
    )

    repo = NotificationRepository(db)
    _consumer = EventConsumer(
        rabbitmq_settings=settings.rabbitmq,
        db_repo=repo,
        redis=redis_client,
        channel_factory=_channel_factory,
    )

    await _consumer.connect()
    consumer_task = asyncio.create_task(_consumer.start_consuming())
    logger.info("RabbitMQ consumer started")

    yield

    logger.info("Shutting down...")
    if _consumer:
        await _consumer.disconnect()
    consumer_task.cancel()
    try:
        await consumer_task
    except asyncio.CancelledError:
        pass

    await db.disconnect()
    logger.info("Database connection closed")

    if _redis:
        await _redis.close()
        logger.info("Redis connection closed")

    if _channel_factory:
        await _channel_factory.close()


app = FastAPI(
    title="Notification Service",
    description="A/B Platform Notification Service",
    version="1.0.0",
    lifespan=lifespan,
)

app.include_router(health_router)


@app.get("/metrics")
async def metrics() -> Response:
    return get_metrics_response()


def main() -> None:
    import uvicorn

    settings = get_settings()
    uvicorn.run(
        "app.main:app",
        host=settings.server.host,
        port=settings.server.port,
        reload=False,
    )


if __name__ == "__main__":
    main()
