from dataclasses import dataclass, field
from enum import Enum
from typing import Any, Optional


class UserRole(str, Enum):
    """User role enumeration."""

    EXPERIMENTER = "EXPERIMENTER"
    APPROVER = "APPROVER"
    ADMIN = "ADMIN"


@dataclass
class User:
    """User domain model."""

    id: str
    email: str
    username: str
    roles: list[UserRole] = field(default_factory=list)

    def has_role(self, role: UserRole) -> bool:
        """Check if user has a specific role."""
        return role in self.roles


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


@dataclass
class ReviewerGroup:
    """Reviewer group domain model."""

    id: str
    name: str
    quorum_size: int = 1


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


@dataclass
class EventSchema:
    """Event schema domain model."""

    schema_type: str = "object"
    properties: dict[str, Any] = field(default_factory=dict)
    required: list[str] = field(default_factory=list)


@dataclass
class Event:
    """Event domain model."""

    id: str
    event_key: str
    name: str
    description: str
    validation_scheme: EventSchema = field(default_factory=EventSchema)


@dataclass
class Metric:
    """Metric domain model."""

    id: str
    metric_key: str
    description: str
    dsl_expression: str
