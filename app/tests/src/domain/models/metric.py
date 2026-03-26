from dataclasses import dataclass


@dataclass
class Metric:
    """Metric domain model."""

    id: str
    metric_key: str
    description: str
    dsl_expression: str
