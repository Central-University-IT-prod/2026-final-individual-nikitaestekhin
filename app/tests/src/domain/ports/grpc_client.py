from abc import ABC, abstractmethod
from typing import Any

from proto.events_pb2 import (
    CreateEventRequest,
    CreateEventResponse,
    CreateEventBatchRequest,
    CreateEventBatchResponse,
)
from proto.features_pb2 import (
    FeatureValueResponse,
    FeatureValuesResponse,
)


class GrpcClientPort(ABC):
    """Abstract base class for gRPC client operations."""

    @abstractmethod
    def get_feature_value(
        self, feature_key: str, subject_id: str, subject_attributes: dict[str, Any]
    ) -> FeatureValueResponse:
        """Get feature value for a subject."""
        pass

    @abstractmethod
    def get_feature_values(
        self,
        subject_id: str,
        feature_keys: list[str],
        subject_attributes: dict[str, Any],
    ) -> FeatureValuesResponse:
        """Get multiple feature values for a subject."""
        pass

    @abstractmethod
    def create_event(self, request: CreateEventRequest) -> CreateEventResponse:
        """Create a single event."""
        pass

    @abstractmethod
    def create_event_batch(
        self, request: CreateEventBatchRequest
    ) -> CreateEventBatchResponse:
        """Create a batch of events."""
        pass

    @abstractmethod
    def close(self) -> None:
        """Close the gRPC connection."""
        pass
