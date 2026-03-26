import asyncpg
from datetime import date
from typing import Any


class DatabaseClient:
    def __init__(self, database_url: str):
        self.database_url = database_url
        self._pool: asyncpg.Pool | None = None

    async def connect(self) -> None:
        self._pool = await asyncpg.create_pool(self.database_url)

    async def disconnect(self) -> None:
        if self._pool:
            await self._pool.close()

    async def get_event_validation_summary(
        self,
        experiment_id: str,
        event_type: str,
    ) -> tuple[int, int]:
        assert self._pool is not None, "Database not connected"
        
        row = await self._pool.fetchrow(
            """
            SELECT 
                COALESCE(SUM(success_count), 0) as success_count,
                COALESCE(SUM(validation_error_count), 0) as error_count
            FROM event_processing_metrics
            WHERE experiment_id = $1 AND event_type = $2
            """,
            experiment_id,
            event_type,
        )
        
        return int(row["success_count"]), int(row["error_count"])

    async def get_events_timeseries(
        self,
        experiment_id: str,
        event_type: str,
        days: int,
    ) -> list[dict[str, Any]]:
        assert self._pool is not None, "Database not connected"
        
        rows = await self._pool.fetch(
            """
            SELECT 
                event_date,
                success_count,
                validation_error_count
            FROM event_processing_metrics
            WHERE experiment_id = $1 
              AND event_type = $2
              AND event_date >= CURRENT_DATE - INTERVAL '1 day' * $3
            ORDER BY event_date
            """,
            experiment_id,
            event_type,
            days,
        )
        
        return [
            {
                "date": str(row["event_date"]),
                "success_count": int(row["success_count"]),
                "error_count": int(row["validation_error_count"]),
            }
            for row in rows
        ]

    async def get_user_distribution(
        self,
        experiment_id: str,
    ) -> list[dict[str, Any]]:
        assert self._pool is not None, "Database not connected"
        
        rows = await self._pool.fetch(
            """
            SELECT 
                variant_id,
                COUNT(*) as user_count
            FROM experiment_decisions
            WHERE experiment_id = $1
            GROUP BY variant_id
            """,
            experiment_id,
        )
        print(rows)
        
        return [
            {
                "variant_name": str(row["variant_id"]),
                "user_count": int(row["user_count"]),
            }
            for row in rows
        ]
