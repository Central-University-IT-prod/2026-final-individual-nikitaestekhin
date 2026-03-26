from dataclasses import dataclass, field
from typing import Any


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
