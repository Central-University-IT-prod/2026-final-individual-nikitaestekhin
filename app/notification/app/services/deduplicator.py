from uuid import UUID

from redis.asyncio import Redis

from app.core.exceptions import RedisError


class Deduplicator:
    DEDUP_TTL_SECONDS = 300  # 5 minutes

    def __init__(self, redis: Redis) -> None:
        self._redis = redis

    async def is_duplicate(self, event_id: UUID, channel_id: UUID) -> bool:
        key = f"dedup:{event_id}:{channel_id}"
        try:
            exists = await self._redis.exists(key)
            if exists:
                return True

            await self._redis.setex(key, self.DEDUP_TTL_SECONDS, "1")
            return False
        except Exception as e:
            raise RedisError(f"Dedup check failed: {e}") from e
