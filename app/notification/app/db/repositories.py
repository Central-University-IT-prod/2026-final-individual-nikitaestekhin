from dataclasses import dataclass
from datetime import datetime
from typing import Any
from uuid import UUID

import asyncpg

from app.core.exceptions import DatabaseError
from app.db.connection import DatabaseConnection


@dataclass
class NotificationChannel:
    id: UUID
    type: str
    address: str
    name: str | None
    is_active: bool
    created_at: datetime
    updated_at: datetime


@dataclass
class NotificationRule:
    id: UUID
    name: str
    event_type: str | None
    severity: str | None
    feature_id: UUID | None
    review_group_id: UUID | None
    message_template: str | None
    rate_limit: int | None
    rate_limit_window_sec: int
    is_active: bool
    created_at: datetime
    updated_at: datetime


@dataclass
class RuleChannel:
    channel_id: UUID
    type: str
    address: str
    name: str | None


SQL_GET_ACTIVE_CHANNELS = """
    SELECT id, type, address, name, is_active, created_at, updated_at
    FROM notification_channels
    WHERE is_active = TRUE
"""

SQL_GET_ACTIVE_RULES = """
    SELECT id, name, event_type, severity, feature_id, review_group_id,
           message_template, rate_limit, rate_limit_window_sec,
           is_active, created_at, updated_at
    FROM notification_rules
    WHERE is_active = TRUE
"""

SQL_GET_RULE_CHANNELS = """
    SELECT rc.channel_id, c.type, c.address, c.name
    FROM notification_rule_channels rc
    JOIN notification_channels c ON rc.channel_id = c.id
    WHERE rc.rule_id = $1 AND c.is_active = TRUE
"""

SQL_GET_RULE_BY_ID = """
    SELECT id, name, event_type, severity, feature_id, review_group_id,
           message_template, rate_limit, rate_limit_window_sec,
           is_active, created_at, updated_at
    FROM notification_rules
    WHERE id = $1
"""


class NotificationRepository:
    def __init__(self, db: DatabaseConnection) -> None:
        self._db = db

    async def get_active_channels(self) -> list[NotificationChannel]:
        try:
            rows = await self._db.fetch(SQL_GET_ACTIVE_CHANNELS)
            return [self._row_to_channel(row) for row in rows]
        except Exception as e:
            raise DatabaseError(f"Failed to get active channels: {e}") from e

    async def get_active_rules(self) -> list[NotificationRule]:
        try:
            rows = await self._db.fetch(SQL_GET_ACTIVE_RULES)
            return [self._row_to_rule(row) for row in rows]
        except Exception as e:
            raise DatabaseError(f"Failed to get active rules: {e}") from e

    async def get_rule_channels(self, rule_id: UUID) -> list[RuleChannel]:
        try:
            rows = await self._db.fetch(SQL_GET_RULE_CHANNELS, rule_id)
            return [self._row_to_rule_channel(row) for row in rows]
        except Exception as e:
            raise DatabaseError(f"Failed to get rule channels: {e}") from e

    async def get_rule_by_id(self, rule_id: UUID) -> NotificationRule | None:
        try:
            row = await self._db.fetchrow(SQL_GET_RULE_BY_ID, rule_id)
            if row is None:
                return None
            return self._row_to_rule(row)
        except Exception as e:
            raise DatabaseError(f"Failed to get rule by id: {e}") from e

    @staticmethod
    def _row_to_channel(row: asyncpg.Record) -> NotificationChannel:
        return NotificationChannel(
            id=row["id"],
            type=row["type"],
            address=row["address"],
            name=row["name"],
            is_active=row["is_active"],
            created_at=row["created_at"],
            updated_at=row["updated_at"],
        )

    @staticmethod
    def _row_to_rule(row: asyncpg.Record) -> NotificationRule:
        return NotificationRule(
            id=row["id"],
            name=row["name"],
            event_type=row["event_type"],
            severity=row["severity"],
            feature_id=row["feature_id"],
            review_group_id=row["review_group_id"],
            message_template=row["message_template"],
            rate_limit=row["rate_limit"],
            rate_limit_window_sec=row["rate_limit_window_sec"],
            is_active=row["is_active"],
            created_at=row["created_at"],
            updated_at=row["updated_at"],
        )

    @staticmethod
    def _row_to_rule_channel(row: asyncpg.Record) -> RuleChannel:
        return RuleChannel(
            channel_id=row["channel_id"],
            type=row["type"],
            address=row["address"],
            name=row["name"],
        )
