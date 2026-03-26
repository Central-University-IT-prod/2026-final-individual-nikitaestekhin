from prometheus_client import CONTENT_TYPE_LATEST, Counter, Histogram, generate_latest
from starlette.responses import Response

metrics_events_received = Counter(
    "notifications_events_received_total",
    "Total events received from RabbitMQ",
)

metrics_events_processed = Counter(
    "notifications_events_processed_total",
    "Total events processed",
)

metrics_sent_total = Counter(
    "notifications_sent_total",
    "Total notifications sent",
    ["channel"],
)

metrics_failed_total = Counter(
    "notifications_failed_total",
    "Total notifications failed",
    ["channel"],
)

metrics_skipped_dedup = Counter(
    "notifications_skipped_dedup_total",
    "Total notifications skipped due to deduplication",
)

metrics_skipped_ratelimit = Counter(
    "notifications_skipped_ratelimit_total",
    "Total notifications skipped due to rate limit",
)

metrics_send_duration = Histogram(
    "notifications_send_duration_seconds",
    "Time spent sending notifications",
    ["channel"],
)


def get_metrics() -> str:
    return generate_latest().decode("utf-8")


def get_metrics_response() -> Response:
    return Response(
        content=generate_latest(),
        media_type=CONTENT_TYPE_LATEST,
    )
