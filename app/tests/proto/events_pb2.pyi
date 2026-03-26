from google.protobuf.internal import containers as _containers
from google.protobuf import descriptor as _descriptor
from google.protobuf import message as _message
from collections.abc import Iterable as _Iterable, Mapping as _Mapping
from typing import ClassVar as _ClassVar, Optional as _Optional, Union as _Union

DESCRIPTOR: _descriptor.FileDescriptor

class CreateEventRequest(_message.Message):
    __slots__ = (
        "event_type",
        "created_at_unix_ms",
        "session_id",
        "experiment_id",
        "subject_id",
        "variant_id",
        "event_id",
        "props",
    )
    EVENT_TYPE_FIELD_NUMBER: _ClassVar[int]
    CREATED_AT_UNIX_MS_FIELD_NUMBER: _ClassVar[int]
    SESSION_ID_FIELD_NUMBER: _ClassVar[int]
    EXPERIMENT_ID_FIELD_NUMBER: _ClassVar[int]
    SUBJECT_ID_FIELD_NUMBER: _ClassVar[int]
    VARIANT_ID_FIELD_NUMBER: _ClassVar[int]
    EVENT_ID_FIELD_NUMBER: _ClassVar[int]
    PROPS_FIELD_NUMBER: _ClassVar[int]
    event_type: str
    created_at_unix_ms: int
    session_id: str
    experiment_id: str
    subject_id: str
    variant_id: str
    event_id: str
    props: str
    def __init__(
        self,
        event_type: _Optional[str] = ...,
        created_at_unix_ms: _Optional[int] = ...,
        session_id: _Optional[str] = ...,
        experiment_id: _Optional[str] = ...,
        subject_id: _Optional[str] = ...,
        variant_id: _Optional[str] = ...,
        event_id: _Optional[str] = ...,
        props: _Optional[str] = ...,
    ) -> None: ...

class CreateEventBatchRequest(_message.Message):
    __slots__ = ("events",)
    EVENTS_FIELD_NUMBER: _ClassVar[int]
    events: _containers.RepeatedCompositeFieldContainer[CreateEventRequest]
    def __init__(
        self, events: _Optional[_Iterable[_Union[CreateEventRequest, _Mapping]]] = ...
    ) -> None: ...

class CreateEventResponse(_message.Message):
    __slots__ = ("success", "error")
    SUCCESS_FIELD_NUMBER: _ClassVar[int]
    ERROR_FIELD_NUMBER: _ClassVar[int]
    success: bool
    error: str
    def __init__(self, success: bool = ..., error: _Optional[str] = ...) -> None: ...

class CreateEventBatchResponse(_message.Message):
    __slots__ = ("total_count", "valid_count", "invalid_count", "errors")
    TOTAL_COUNT_FIELD_NUMBER: _ClassVar[int]
    VALID_COUNT_FIELD_NUMBER: _ClassVar[int]
    INVALID_COUNT_FIELD_NUMBER: _ClassVar[int]
    ERRORS_FIELD_NUMBER: _ClassVar[int]
    total_count: int
    valid_count: int
    invalid_count: int
    errors: _containers.RepeatedCompositeFieldContainer[EventValidationError]
    def __init__(
        self,
        total_count: _Optional[int] = ...,
        valid_count: _Optional[int] = ...,
        invalid_count: _Optional[int] = ...,
        errors: _Optional[_Iterable[_Union[EventValidationError, _Mapping]]] = ...,
    ) -> None: ...

class EventValidationError(_message.Message):
    __slots__ = ("event_id", "event_type", "reason", "field_path")
    EVENT_ID_FIELD_NUMBER: _ClassVar[int]
    EVENT_TYPE_FIELD_NUMBER: _ClassVar[int]
    REASON_FIELD_NUMBER: _ClassVar[int]
    FIELD_PATH_FIELD_NUMBER: _ClassVar[int]
    event_id: str
    event_type: str
    reason: str
    field_path: str
    def __init__(
        self,
        event_id: _Optional[str] = ...,
        event_type: _Optional[str] = ...,
        reason: _Optional[str] = ...,
        field_path: _Optional[str] = ...,
    ) -> None: ...
