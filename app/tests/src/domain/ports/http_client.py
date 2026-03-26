from abc import ABC, abstractmethod
from typing import Any, Optional


class HttpClientPort(ABC):
    """Abstract base class for HTTP client operations."""

    @abstractmethod
    def create_user(
        self,
        email: str,
        username: str,
        password: str,
        roles: list[str],
    ) -> dict[str, Any]:
        """Create a new user."""
        pass

    @abstractmethod
    def login(self, email: str, password: str) -> str:
        """Login and get access token."""
        pass

    @abstractmethod
    def create_feature(
        self, feature_key: str, default_value: str, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Create a new feature flag."""
        pass

    @abstractmethod
    def create_experiment(
        self,
        feature_key: str,
        name: str,
        audience_percentage: int,
        variants: list[dict[str, Any]],
        targeting_dsl: str = "",
        auth: Optional[str] = None,
        metrics: Optional[list[str]] = None,
    ) -> dict[str, Any]:
        """Create a new experiment."""
        pass

    @abstractmethod
    def get_experiment_version(
        self,
        experiment_id: str,
        version_number: Optional[int] = None,
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Get experiment version."""
        pass

    @abstractmethod
    def submit_for_review(
        self, experiment_id: str, version_number: int, auth: str
    ) -> dict[str, Any]:
        """Submit experiment for review."""
        pass

    @abstractmethod
    def submit_review_decision(
        self,
        experiment_id: str,
        version_number: int,
        decision: str,
        auth: str,
        comment: Optional[str] = None,
    ) -> dict[str, Any]:
        """Submit review decision."""
        pass

    @abstractmethod
    def start_experiment(self, experiment_id: str, auth: str) -> dict[str, Any]:
        """Start an experiment."""
        pass

    @abstractmethod
    def create_reviewer_group(
        self, name: str, quorum_size: int = 1, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Create a reviewer group."""
        pass

    @abstractmethod
    def add_experimenter_to_reviewer_group(
        self, experimenter_id: str, reviewer_group_id: str, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Add experimenter to reviewer group."""
        pass

    @abstractmethod
    def add_reviewer_to_reviewer_group(
        self, reviewer_id: str, reviewer_group_id: str, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Add reviewer to reviewer group."""
        pass

    @abstractmethod
    def create_event(
        self,
        event_key: str,
        name: str,
        description: str,
        validation_scheme: dict[str, Any],
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Create an event type."""
        pass

    @abstractmethod
    def create_metric(
        self,
        metric_key: str,
        description: str,
        dsl_expression: str,
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Create a metric."""
        pass

    @abstractmethod
    def complete_experiment(self, experiment_id: str, auth: str) -> dict[str, Any]:
        """Complete an experiment and get results."""
        pass

    @abstractmethod
    def close(self) -> None:
        """Close the HTTP connection."""
        pass
