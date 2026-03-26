from google.protobuf.internal import containers as _containers
from google.protobuf import descriptor as _descriptor
from google.protobuf import message as _message
from collections.abc import Iterable as _Iterable, Mapping as _Mapping
from typing import ClassVar as _ClassVar, Optional as _Optional, Union as _Union

DESCRIPTOR: _descriptor.FileDescriptor

class FeatureValueRequest(_message.Message):
    __slots__ = ("feature_key", "subject_id", "subject_attributes")
    FEATURE_KEY_FIELD_NUMBER: _ClassVar[int]
    SUBJECT_ID_FIELD_NUMBER: _ClassVar[int]
    SUBJECT_ATTRIBUTES_FIELD_NUMBER: _ClassVar[int]
    feature_key: str
    subject_id: str
    subject_attributes: str
    def __init__(
        self,
        feature_key: _Optional[str] = ...,
        subject_id: _Optional[str] = ...,
        subject_attributes: _Optional[str] = ...,
    ) -> None: ...

class FeatureValuesRequest(_message.Message):
    __slots__ = ("subject_id", "subject_attributes", "features")
    SUBJECT_ID_FIELD_NUMBER: _ClassVar[int]
    SUBJECT_ATTRIBUTES_FIELD_NUMBER: _ClassVar[int]
    FEATURES_FIELD_NUMBER: _ClassVar[int]
    subject_id: str
    subject_attributes: str
    features: _containers.RepeatedCompositeFieldContainer[FeatureFlagRequest]
    def __init__(
        self,
        subject_id: _Optional[str] = ...,
        subject_attributes: _Optional[str] = ...,
        features: _Optional[_Iterable[_Union[FeatureFlagRequest, _Mapping]]] = ...,
    ) -> None: ...

class FeatureFlagRequest(_message.Message):
    __slots__ = ("feature_key",)
    FEATURE_KEY_FIELD_NUMBER: _ClassVar[int]
    feature_key: str
    def __init__(self, feature_key: _Optional[str] = ...) -> None: ...

class FeatureValueResponse(_message.Message):
    __slots__ = ("value", "variant_id", "experiment_id")
    VALUE_FIELD_NUMBER: _ClassVar[int]
    VARIANT_ID_FIELD_NUMBER: _ClassVar[int]
    EXPERIMENT_ID_FIELD_NUMBER: _ClassVar[int]
    value: str
    variant_id: str
    experiment_id: str
    def __init__(
        self,
        value: _Optional[str] = ...,
        variant_id: _Optional[str] = ...,
        experiment_id: _Optional[str] = ...,
    ) -> None: ...

class FeatureValuesResponse(_message.Message):
    __slots__ = ("feature_values",)

    class FeatureValuesEntry(_message.Message):
        __slots__ = ("key", "value")
        KEY_FIELD_NUMBER: _ClassVar[int]
        VALUE_FIELD_NUMBER: _ClassVar[int]
        key: str
        value: FeatureValueResponse
        def __init__(
            self,
            key: _Optional[str] = ...,
            value: _Optional[_Union[FeatureValueResponse, _Mapping]] = ...,
        ) -> None: ...

    FEATURE_VALUES_FIELD_NUMBER: _ClassVar[int]
    feature_values: _containers.MessageMap[str, FeatureValueResponse]
    def __init__(
        self, feature_values: _Optional[_Mapping[str, FeatureValueResponse]] = ...
    ) -> None: ...
