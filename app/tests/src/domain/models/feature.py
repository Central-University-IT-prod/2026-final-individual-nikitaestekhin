from dataclasses import dataclass
from typing import Optional


@dataclass
class Feature:
    """Feature flag domain model."""

    id: str
    feature_key: str
    default_value: str


@dataclass
class FeatureValue:
    """Feature value response model."""

    value: str
    variant_id: Optional[str] = None
    experiment_id: Optional[str] = None
