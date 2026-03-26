import asyncio
import logging
import time

import aio_pika
from redis.asyncio import Redis

from app.api.routes.metrics import (
    metrics_events_processed,
    metrics_events_received,
    metrics_failed_total,
    metrics_send_duration,
    metrics_sent_total,
    metrics_skipped_dedup,
    metrics_skipped_ratelimit,
)
from app.channels.factory import ChannelFactory
from app.config import RabbitMQSettings
from app.core.events import NotificationEvent
from app.core.exceptions import RabbitMQError
from app.db.repositories import NotificationRepository, NotificationRule, RuleChannel
from app.services.deduplicator import Deduplicator
from app.services.rate_limiter import RateLimiter
from app.services.rule_matcher import match_rules
from app.services.template_renderer import TemplateRenderer

logger = logging.getLogger(__name__)


class EventConsumer:
    def __init__(
        self,
        rabbitmq_settings: RabbitMQSettings,
        db_repo: NotificationRepository,
        redis: Redis,
        channel_factory: ChannelFactory,
    ) -> None:
        self._settings = rabbitmq_settings
        self._db_repo = db_repo
        self._redis = redis
        self._channel_factory = channel_factory
        self._connection: aio_pika.RobustConnection | None = None
        self._channel: aio_pika.RobustChannel | None = None

        self._rate_limiter = RateLimiter(redis)
        self._deduplicator = Deduplicator(redis)
        self._template_renderer = TemplateRenderer()

        self._running = False

    async def connect(self) -> None:
        try:
            logger.info(f"Connecting to RabbitMQ at {self._settings.url}")
            self._connection = await aio_pika.connect_robust(self._settings.url)
            self._channel = await self._connection.channel()
            await self._channel.set_qos(prefetch_count=10)
            logger.info("Connected to RabbitMQ successfully")
        except Exception as e:
            logger.error(f"Failed to connect to RabbitMQ: {e}", exc_info=True)
            raise RabbitMQError(f"Failed to connect to RabbitMQ: {e}") from e

    async def disconnect(self) -> None:
        self._running = False
        if self._channel:
            await self._channel.close()
        if self._connection:
            await self._connection.close()
        await self._channel_factory.close()
        logger.info("Disconnected from RabbitMQ")

    async def start_consuming(self) -> None:
        if not self._channel:
            raise RabbitMQError("Not connected to RabbitMQ")

        self._running = True

        await self._channel.declare_exchange(
            self._settings.rabbitmq_exchange,
            aio_pika.ExchangeType.TOPIC,
            durable=True,
        )
        logger.info(f"Declared exchange: {self._settings.rabbitmq_exchange}")

        queue = await self._channel.declare_queue(
            self._settings.rabbitmq_queue,
            durable=True,
        )
        logger.info(f"Declared queue: {self._settings.rabbitmq_queue}")

        await queue.bind(
            self._settings.rabbitmq_exchange, routing_key=self._settings.rabbitmq_queue
        )
        logger.info(
            f"Bound queue {self._settings.rabbitmq_queue} to exchange {self._settings.rabbitmq_exchange}"
        )

        await queue.consume(self._process_message)
        logger.info(f"Started consuming from queue: {self._settings.rabbitmq_queue}")

        while self._running:
            await asyncio.sleep(1)

    async def _process_message(self, message: aio_pika.IncomingMessage) -> None:
        logger.info(
            f"Received message from RabbitMQ: delivery_tag={message.delivery_tag}, body_size={len(message.body)} bytes"
        )

        async with message.process():
            try:
                metrics_events_received.inc()
                logger.debug(f"Message body: {message.body.decode('utf-8')[:500]}")

                event = self._parse_event(message.body)
                if event is None:
                    logger.warning("Failed to parse event, skipping message")
                    return

                logger.info(
                    f"Parsed event: event_id={event.event_id}, event_type={event.event_type}"
                )

                rules = await self._db_repo.get_active_rules()
                logger.info(f"Loaded {len(rules)} active rules from database")

                matched_rules = match_rules(event, rules)

                if not matched_rules:
                    logger.info(
                        f"No matching rules for event {event.event_id} (event_type={event.event_type})"
                    )
                    metrics_events_processed.inc()
                    return

                logger.info(
                    f"Matched {len(matched_rules)} rules for event {event.event_id}"
                )

                for rule in matched_rules:
                    await self._process_rule(rule, event)

                metrics_events_processed.inc()
                logger.info(f"Successfully processed event {event.event_id}")

            except Exception as e:
                logger.error(f"Error processing message: {e}", exc_info=True)
                metrics_failed_total.inc()

    def _parse_event(self, body: bytes) -> NotificationEvent | None:
        try:
            body_str = body.decode("utf-8")
            logger.debug(f"Parsing event from JSON: {body_str[:200]}")
            return NotificationEvent.model_validate_json(body_str)
        except Exception as e:
            logger.error(f"Failed to parse event: {e}", exc_info=True)
            return None

    async def _process_rule(
        self, rule: NotificationRule, event: NotificationEvent
    ) -> None:
        logger.debug(f"Processing rule: {rule.name} (id={rule.id})")

        if rule.rate_limit is not None:
            allowed = await self._rate_limiter.check_rate_limit(
                rule.id,
                rule.rate_limit,
                rule.rate_limit_window_sec,
            )
            if not allowed:
                logger.info(f"Rate limit exceeded for rule {rule.id}, skipping")
                metrics_skipped_ratelimit.inc()
                return

        channels = await self._db_repo.get_rule_channels(rule.id)

        if not channels:
            logger.warning(
                f"No channels configured for rule {rule.name} (id={rule.id})"
            )
            return

        logger.debug(f"Found {len(channels)} channels for rule {rule.name}")

        for channel in channels:
            await self._process_channel(rule, event, channel)

    async def _process_channel(
        self,
        rule: NotificationRule,
        event: NotificationEvent,
        channel: RuleChannel,
    ) -> None:
        logger.debug(f"Processing channel: {channel.type} -> {channel.address}")

        is_dup = await self._deduplicator.is_duplicate(
            event.event_id, channel.channel_id
        )
        if is_dup:
            logger.info(
                f"Duplicate event {event.event_id} for channel {channel.type} ({channel.address}), skipping"
            )
            metrics_skipped_dedup.inc()
            return

        message_text = self._template_renderer.render(rule, event)
        logger.debug(f"Rendered message: {message_text[:100]}...")

        await self._send_notification(channel, message_text)

    async def _send_notification(self, channel: RuleChannel, message: str) -> None:
        channel_handler = self._channel_factory.get_channel(channel.type)

        start_time = time.time()
        try:
            result = await channel_handler.send(channel.address, message)

            duration = time.time() - start_time
            metrics_send_duration.labels(channel=channel.type).observe(duration)

            if result.success:
                metrics_sent_total.labels(channel=channel.type).inc()
                logger.info(
                    f"Notification sent via {channel.type} to {channel.address}",
                    extra={"message_id": result.message_id},
                )
            else:
                metrics_failed_total.labels(channel=channel.type).inc()
                logger.error(
                    f"Notification failed via {channel.type}: {result.error}",
                )
        except Exception as e:
            duration = time.time() - start_time
            metrics_send_duration.labels(channel=channel.type).observe(duration)
            metrics_failed_total.labels(channel=channel.type).inc()
            logger.error(f"Exception sending notification via {channel.type}: {e}")
