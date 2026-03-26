from uuid import UUID

from redis.asyncio import Redis

from app.core.exceptions import RedisError


class RateLimiter:
    def __init__(self, redis: Redis) -> None:
        self._redis = redis

    async def check_rate_limit(
        self,
        rule_id: UUID,
        limit: int,
        window_sec: int,
    ) -> bool:
        key = f"ratelimit:{rule_id}"
        try:
            current = await self._redis.get(key)
            if current is None:
                await self._redis.setex(key, window_sec, 1)
                return True

            if int(current) >= limit:
                return False

            await self._redis.incr(key)
            return True
        except Exception as e:
            raise RedisError(f"Rate limit check failed: {e}") from e
