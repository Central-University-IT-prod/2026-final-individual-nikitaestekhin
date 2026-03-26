from typing import Optional

from src.domain.models.metric import Metric
from src.domain.ports.http_client import HttpClientPort


class MetricService:
    """Service for metric operations."""

    def __init__(self, http_client: HttpClientPort):
        """Initialize metric service.

        Args:
            http_client: HTTP client adapter.
        """
        self._http_client = http_client

    def create_metric(
        self,
        metric_key: str,
        description: str,
        dsl_expression: str,
        auth: Optional[str] = None,
    ) -> Metric:
        """Create a new metric.

        Args:
            metric_key: Unique metric key.
            description: Metric description.
            dsl_expression: DSL expression for calculation.
            auth: Optional authentication token (uses admin token if not provided).

        Returns:
            Created Metric object.
        """
        response = self._http_client.create_metric(
            metric_key=metric_key,
            description=description,
            dsl_expression=dsl_expression,
            auth=auth,
        )

        return Metric(
            id=response["id"],
            metric_key=response["metricKey"],
            description=response.get("description", ""),
            dsl_expression=response["dslExpression"],
        )
