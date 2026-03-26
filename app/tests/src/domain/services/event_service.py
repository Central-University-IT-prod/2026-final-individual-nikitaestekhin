import time
from typing import Any, Optional

from proto.events_pb2 import CreateEventRequest, CreateEventBatchRequest
from proto.events_pb2 import CreateEventBatchResponse
from src.domain.models.event import Event, EventSchema
from src.domain.ports.grpc_client import GrpcClientPort
from src.domain.ports.http_client import HttpClientPort


class EventService:
    """Service for event operations."""

    def __init__(
        self,
        http_client: HttpClientPort,
        grpc_client: GrpcClientPort,
    ):
        """Initialize event service.

        Args:
            http_client: HTTP client adapter.
            grpc_client: gRPC client adapter.
        """
        self._http_client = http_client
        self._grpc_client = grpc_client

    def create_event(
        self,
        event_key: str,
        name: str,
        description: str,
        validation_scheme: dict[str, Any],
        auth: Optional[str] = None,
    ) -> Event:
        """Create a new event type.

        Args:
            event_key: Unique event key.
            name: Event name.
            description: Event description.
            validation_scheme: JSON schema for validation.
            auth: Optional authentication token (uses admin token if not provided).

        Returns:
            Created Event object.
        """
        response = self._http_client.create_event(
            event_key=event_key,
            name=name,
            description=description,
            validation_scheme=validation_scheme,
            auth=auth,
        )

        schema = EventSchema(
            schema_type=response.get("validationScheme", {}).get("type", "object"),
            properties=response.get("validationScheme", {}).get("properties", {}),
            required=response.get("validationScheme", {}).get("required", []),
        )

        return Event(
            id=response["id"],
            event_key=response["eventKey"],
            name=response["name"],
            description=response.get("description", ""),
            validation_scheme=schema,
        )

    def send_event(
        self,
        event_type: str,
        subject_id: str,
        session_id: str,
        event_id: str,
        props: dict[str, Any],
        variant_id: str,
        experiment_id: str,
        created_at_unix_ms: Optional[int] = None,
    ) -> bool:
        """Send an event via gRPC.

        Args:
            event_type: Event type/key.
            subject_id: Subject ID.
            session_id: Session ID.
            event_id: Unique event ID.
            props: Event properties as JSON string.
            variant_id: Variant ID.
            experiment_id: Experiment ID.
            created_at_unix_ms: Optional timestamp.

        Returns:
            True if event was sent successfully.
        """
        import json

        if created_at_unix_ms is None:
            created_at_unix_ms = int(time.time() * 1000)

        request = CreateEventRequest(
            event_type=event_type,
            created_at_unix_ms=created_at_unix_ms,
            session_id=session_id,
            experiment_id=experiment_id,
            subject_id=subject_id,
            variant_id=variant_id,
            event_id=event_id,
            props=json.dumps(props),
        )

        response = self._grpc_client.create_event(request)
        return response.success

    def send_event_raw(
        self,
        event_type: str,
        subject_id: str,
        session_id: str,
        event_id: str,
        props: dict[str, Any],
        variant_id: Optional[str] = None,
        experiment_id: Optional[str] = None,
        created_at_unix_ms: Optional[int] = None,
    ) -> tuple[bool, str]:
        """Send an event and return success status with error message.

        Args:
            event_type: Event type/key.
            subject_id: Subject ID.
            session_id: Session ID.
            event_id: Unique event ID.
            props: Event properties.
            variant_id: Optional variant ID.
            experiment_id: Optional experiment ID.
            created_at_unix_ms: Optional timestamp.

        Returns:
            Tuple of (success, error_message).
        """
        import json

        if created_at_unix_ms is None:
            created_at_unix_ms = int(time.time() * 1000)

        request = CreateEventRequest(
            event_type=event_type,
            created_at_unix_ms=created_at_unix_ms,
            session_id=session_id,
            subject_id=subject_id,
            event_id=event_id,
            props=json.dumps(props),
        )

        # Only set optional fields if provided
        if variant_id:
            request.variant_id = variant_id
        if experiment_id:
            request.experiment_id = experiment_id

        response = self._grpc_client.create_event(request)
        return response.success, response.error

    def send_events_batch(
        self,
        events: list[dict[str, Any]],
    ) -> CreateEventBatchResponse:
        """Send a batch of events via gRPC.

        Args:
            events: List of event dictionaries with keys:
                - event_type: Event type/key
                - subject_id: Subject ID
                - session_id: Session ID
                - event_id: Unique event ID
                - props: Event properties dict
                - variant_id: Optional variant ID
                - experiment_id: Optional experiment ID
                - created_at_unix_ms: Optional timestamp

        Returns:
            CreateEventBatchResponse with total_count, valid_count, invalid_count, errors.
        """
        import json

        requests = []
        for event in events:
            created_at = event.get("created_at_unix_ms", int(time.time() * 1000))
            request = CreateEventRequest(
                event_type=event["event_type"],
                created_at_unix_ms=created_at,
                session_id=event["session_id"],
                subject_id=event["subject_id"],
                event_id=event["event_id"],
                props=json.dumps(event.get("props", {})),
            )
            if event.get("variant_id"):
                request.variant_id = event["variant_id"]
            if event.get("experiment_id"):
                request.experiment_id = event["experiment_id"]
            requests.append(request)

        batch_request = CreateEventBatchRequest(events=requests)
        return self._grpc_client.create_event_batch(batch_request)
