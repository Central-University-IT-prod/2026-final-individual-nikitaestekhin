from typing import Any

import grpc

from proto.events_pb2 import (
    CreateEventRequest,
    CreateEventResponse,
    CreateEventBatchRequest,
    CreateEventBatchResponse,
)
from proto.events_pb2_grpc import EventIngestionServiceStub
from proto.features_pb2 import (
    FeatureValueRequest,
    FeatureValueResponse,
    FeatureValuesRequest,
    FeatureValuesResponse,
)
from proto.features_pb2_grpc import DecideServiceStub
from src.domain.ports.grpc_client import GrpcClientPort


class GrpcClientAdapter(GrpcClientPort):
    def __init__(self, target: str, timeout: float = 30.0):
        """Initialize gRPC client.

        Args:
            target: gRPC server target (host:port).
            timeout: Request timeout in seconds.
        """
        self.target = target
        self.timeout = timeout
        self._channel: grpc.Channel | None = None
        self._decide_stub: DecideServiceStub | None = None
        self._event_stub: EventIngestionServiceStub | None = None

    def _get_channel(self) -> grpc.Channel:
        """Get or create gRPC channel."""
        if self._channel is None:
            self._channel = grpc.insecure_channel(self.target)
        return self._channel

    def _get_decide_stub(self) -> DecideServiceStub:
        """Get DecideService stub."""
        if self._decide_stub is None:
            self._decide_stub = DecideServiceStub(self._get_channel())
        return self._decide_stub

    def _get_event_stub(self) -> EventIngestionServiceStub:
        """Get EventIngestionService stub."""
        if self._event_stub is None:
            self._event_stub = EventIngestionServiceStub(self._get_channel())
        return self._event_stub

    def get_feature_value(
        self, feature_key: str, subject_id: str, subject_attributes: dict[str, Any]
    ) -> FeatureValueResponse:
        """Get feature value for a subject."""
        import json

        request = FeatureValueRequest(
            feature_key=feature_key,
            subject_id=subject_id,
            subject_attributes=json.dumps(subject_attributes),
        )
        return self._get_decide_stub().GetFeatureValue(request, timeout=self.timeout)

    def get_feature_values(
        self,
        subject_id: str,
        feature_keys: list[str],
        subject_attributes: dict[str, Any],
    ) -> FeatureValuesResponse:
        """Get multiple feature values for a subject."""
        import json

        from proto.features_pb2 import FeatureFlagRequest

        features = [FeatureFlagRequest(feature_key=key) for key in feature_keys]
        request = FeatureValuesRequest(
            subject_id=subject_id,
            subject_attributes=json.dumps(subject_attributes),
            features=features,
        )
        return self._get_decide_stub().GetFeatureValues(request, timeout=self.timeout)

    def create_event(self, request: CreateEventRequest) -> CreateEventResponse:
        """Create a single event."""
        return self._get_event_stub().CreateEvent(request, timeout=self.timeout)

    def create_event_batch(
        self, request: CreateEventBatchRequest
    ) -> CreateEventBatchResponse:
        """Create a batch of events."""
        return self._get_event_stub().CreateEventBatch(request, timeout=self.timeout)

    def close(self) -> None:
        """Close the gRPC connection."""
        if self._channel is not None:
            self._channel.close()
            self._channel = None
            self._decide_stub = None
            self._event_stub = None
