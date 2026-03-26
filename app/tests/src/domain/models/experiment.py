from dataclasses import dataclass, field
from enum import Enum


class ExperimentStatus(str, Enum):
    """Experiment status enumeration."""

    DRAFT = "DRAFT"
    IN_REVIEW = "IN_REVIEW"
    APPROVED = "APPROVED"
    REJECTED = "REJECTED"
    RUNNING = "RUNNING"
    COMPLETED = "COMPLETED"


@dataclass
class ExperimentVariant:
    """Experiment variant domain model."""

    name: str
    value: str
    weight: int


@dataclass
class Experiment:
    """Experiment domain model."""

    id: str
    feature_key: str
    name: str
    audience_percentage: int
    variants: list[ExperimentVariant] = field(default_factory=list)
    targeting_dsl: str = ""
    status: ExperimentStatus = ExperimentStatus.DRAFT
    metrics: list[str] = field(default_factory=list)


@dataclass
class ExperimentVersion:
    """Experiment version domain model."""

    version_number: int
    experiment_id: str
    status: ExperimentStatus
    audience_percentage: int
    variants: list[ExperimentVariant] = field(default_factory=list)
    targeting_dsl: str = ""
    metrics: list[str] = field(default_factory=list)
