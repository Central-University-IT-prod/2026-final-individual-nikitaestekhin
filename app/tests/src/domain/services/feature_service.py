from typing import Any, Optional

from src.domain.models.feature import Feature, FeatureValue
from src.domain.ports.grpc_client import GrpcClientPort
from src.domain.ports.http_client import HttpClientPort


class FeatureService:
    """Service for feature flag operations."""

    def __init__(
        self,
        http_client: HttpClientPort,
        grpc_client: GrpcClientPort,
    ):
        """Initialize feature service.

        Args:
            http_client: HTTP client adapter.
            grpc_client: gRPC client adapter.
        """
        self._http_client = http_client
        self._grpc_client = grpc_client

    def create_feature(
        self, feature_key: str, default_value: str, auth: Optional[str] = None
    ) -> Feature:
        """Create a new feature flag.

        Args:
            feature_key: Unique feature key.
            default_value: Default value for the feature.
            auth: Optional authentication token (uses admin token if not provided).

        Returns:
            Created Feature object.
        """
        response = self._http_client.create_feature(
            feature_key=feature_key,
            default_value=default_value,
            auth=auth,
        )

        return Feature(
            id=response["id"],
            feature_key=response["featureKey"],
            default_value=response["defaultValue"],
        )

    def get_feature_value(
        self,
        feature_key: str,
        user_data: dict[str, Any],
    ) -> FeatureValue:
        """Get feature value for a user.

        Args:
            feature_key: Feature key to evaluate.
            user_data: User data containing sub_id, session_id, request_data.

        Returns:
            FeatureValue object with the evaluated value.
        """
        import json

        subject_id = user_data["sub_id"]
        # Extract user attributes from request_data.user for targeting DSL
        request_data = user_data.get("request_data", {})
        subject_attributes = json.dumps(request_data.get("user", request_data))

        response = self._grpc_client.get_feature_value(
            feature_key=feature_key,
            subject_id=subject_id,
            subject_attributes=subject_attributes,
        )

        return FeatureValue(
            value=response.value,
            variant_id=response.variant_id if response.variant_id else None,
            experiment_id=response.experiment_id if response.experiment_id else None,
        )

    def get_feature_values(
        self,
        feature_keys: list[str],
        user_data: dict[str, Any],
    ) -> dict[str, FeatureValue]:
        """Get multiple feature values for a user in a single batch request.

        Args:
            feature_keys: List of feature keys to evaluate.
            user_data: User data containing sub_id, session_id, request_data.

        Returns:
            Dictionary mapping feature_key to FeatureValue.
        """
        import json

        subject_id = user_data["sub_id"]
        request_data = user_data.get("request_data", {})
        subject_attributes = json.dumps(request_data.get("user", request_data))

        response = self._grpc_client.get_feature_values(
            feature_keys=feature_keys,
            subject_id=subject_id,
            subject_attributes=subject_attributes,
        )

        # Convert response map to dictionary
        result = {}
        for key, value_response in response.feature_values.items():
            result[key] = FeatureValue(
                value=value_response.value,
                variant_id=(
                    value_response.variant_id if value_response.variant_id else None
                ),
                experiment_id=(
                    value_response.experiment_id
                    if value_response.experiment_id
                    else None
                ),
            )
        return result
