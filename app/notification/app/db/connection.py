import asyncpg

from app.config import DatabaseSettings
from app.core.exceptions import DatabaseError


class DatabaseConnection:
    def __init__(self, settings: DatabaseSettings) -> None:
        self._settings = settings
        self._pool: asyncpg.Pool | None = None

    async def connect(self) -> None:
        try:
            self._pool = await asyncpg.create_pool(
                dsn=self._settings.database_url,
                min_size=2,
                max_size=10,
            )
        except Exception as e:
            raise DatabaseError(f"Failed to connect to database: {e}") from e

    async def disconnect(self) -> None:
        if self._pool:
            await self._pool.close()

    @property
    def pool(self) -> asyncpg.Pool:
        if self._pool is None:
            raise DatabaseError("Database connection not initialized")
        return self._pool

    async def fetch(self, query: str, *args: object) -> list[asyncpg.Record]:
        return await self._pool.fetch(query, *args)

    async def fetchrow(self, query: str, *args: object) -> asyncpg.Record | None:
        return await self._pool.fetchrow(query, *args)

    async def fetchval(self, query: str, *args: object) -> object | None:
        return await self._pool.fetchval(query, *args)

    async def execute(self, query: str, *args: object) -> str:
        return await self._pool.execute(query, *args)
