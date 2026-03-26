import json
from typing import Any, Optional

import httpx

from src.domain.ports.http_client import HttpClientPort


class HttpClientAdapter(HttpClientPort):
    """HTTP client adapter implementation."""

    def __init__(
        self, base_url: str, timeout: float = 5.0, admin_token: Optional[str] = None
    ):
        """Initialize HTTP client.

        Args:
            base_url: Base URL of the API.
            timeout: Request timeout in seconds.
            admin_token: Optional admin authentication token.
        """
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout
        self._admin_token = admin_token
        self._client = httpx.Client(
            base_url=self.base_url,
            timeout=timeout,
            headers={"Content-Type": "application/json"},
        )

    def _request(
        self,
        method: str,
        path: str,
        json_data: Optional[dict[str, Any]] = None,
        auth: Optional[str] = None,
    ) -> httpx.Response:
        """Make HTTP request."""
        headers = {}
        # Use provided auth token, or admin token, or none
        token = auth or self._admin_token
        if token:
            headers["Authorization"] = f"Bearer {token}"

        response = self._client.request(
            method=method,
            url=path,
            json=json_data,
            headers=headers,
        )
        return response

    def create_user(
        self,
        email: str,
        username: str,
        password: str,
        roles: list[str],
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Create a new user."""
        # Use admin token if no auth provided
        token = auth or self._admin_token
        response = self._request(
            method="POST",
            path="/api/v1/users",
            json_data={
                "email": email,
                "username": username,
                "password": password,
                "roles": roles,
            },
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def login(self, email: str, password: str) -> str:
        """Login and get access token."""
        response = self._request(
            method="POST",
            path="/api/v1/auth/login",
            json_data={"email": email, "password": password},
        )
        response.raise_for_status()
        data = response.json()
        # Support multiple token field names
        return data.get("accessToken", data.get("access_token", data.get("token", "")))

    def create_feature(
        self, feature_key: str, default_value: str, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Create a new feature flag."""
        # Use admin token if no auth provided
        token = auth or self._admin_token
        response = self._request(
            method="POST",
            path="/api/v1/features",
            json_data={
                "featureKey": feature_key,
                "featureType": "STRING",
                "defaultValue": default_value,
                "description": "Default description",
                "featureTypeMetadata": {},
            },
            auth=token,
        )
        response.raise_for_status()
        return response.json()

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
        # Use admin token if no auth provided
        token = auth or self._admin_token
        payload: dict[str, Any] = {
            "featureKey": feature_key,
            "name": name,
            "audiencePercentage": audience_percentage,
            "variants": variants,
            "targetingDslRaw": targeting_dsl,
            "guardrailDslRaw": "",
            "metricIds": metrics or [],
            "durationSeconds": 60 * 60,
        }

        response = self._request(
            method="POST",
            path="/api/v1/experiments",
            json_data=payload,
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def get_experiment_version(
        self,
        experiment_id: str,
        version_number: Optional[int] = None,
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Get experiment version."""
        # Use admin token if no auth provided
        token = auth or self._admin_token
        if version_number is not None:
            path = f"/api/v1/experiments/{experiment_id}/versions/{version_number}"
        else:
            path = f"/api/v1/experiments/{experiment_id}/current-version"

        response = self._request(method="GET", path=path, auth=token)
        response.raise_for_status()
        return response.json()

    def submit_for_review(
        self, experiment_id: str, version_number: int, auth: str
    ) -> dict[str, Any]:
        """Submit experiment for review."""
        response = self._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment_id}/versions/{version_number}/submit-review",
            json_data={},
            auth=auth,
        )
        response.raise_for_status()
        return response.json()

    def submit_review_decision(
        self,
        experiment_id: str,
        version_number: int,
        decision: str,
        auth: str,
        comment: Optional[str] = None,
    ) -> dict[str, Any]:
        """Submit review decision."""
        payload: dict[str, Any] = {"decision": decision}
        if comment:
            payload["comment"] = comment

        response = self._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment_id}/versions/{version_number}/review",
            json_data=payload,
            auth=auth,
        )
        # API returns 204 No Content on success
        if response.status_code == 204:
            return {}
        response.raise_for_status()
        return response.json()

    def start_experiment(self, experiment_id: str, auth: str) -> dict[str, Any]:
        """Start an experiment."""
        response = self._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment_id}/start",
            json_data={},
            auth=auth,
        )
        response.raise_for_status()
        return response.json()

    def create_reviewer_group(
        self, name: str, quorum_size: int = 1, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Create a reviewer group."""
        # Use admin token if no auth provided
        token = auth or self._admin_token
        response = self._request(
            method="POST",
            path="/api/v1/review-groups",
            json_data={
                "name": name,
                "quorumSize": quorum_size,
                "description": "Approve group",
            },
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def add_experimenter_to_reviewer_group(
        self, experimenter_id: str, reviewer_group_id: str, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Add experimenter to reviewer group."""
        # Use admin token if no auth provided
        token = auth or self._admin_token
        response = self._request(
            method="POST",
            path=f"/api/v1/review-groups/{reviewer_group_id}/experimenters",
            json_data={"userId": experimenter_id},
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def add_reviewer_to_reviewer_group(
        self, reviewer_id: str, reviewer_group_id: str, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Add reviewer to reviewer group."""
        # Use admin token if no auth provided
        token = auth or self._admin_token
        response = self._request(
            method="POST",
            path=f"/api/v1/review-groups/{reviewer_group_id}/reviewers",
            json_data={"userId": reviewer_id},
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def create_event(
        self,
        event_key: str,
        name: str,
        description: str,
        validation_scheme: dict[str, Any],
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Create an event type."""
        # Use admin token if no auth provided
        token = auth or self._admin_token
        response = self._request(
            method="POST",
            path="/api/v1/events",
            json_data={
                "eventKey": event_key,
                "name": name,
                "description": description,
                "validationSchema": validation_scheme,
            },
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def create_metric(
        self,
        metric_key: str,
        description: str,
        dsl_expression: str,
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Create a metric."""
        # Use admin token if no auth provided
        token = auth or self._admin_token
        response = self._request(
            method="POST",
            path="/api/v1/metrics",
            json_data={
                "metricKey": metric_key,
                "description": description,
                "dslExpression": dsl_expression,
            },
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def complete_experiment(self, experiment_id: str, auth: str) -> dict[str, Any]:
        """Complete an experiment and get results."""
        response = self._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment_id}/complete",
            json_data={},
            auth=auth,
        )
        response.raise_for_status()
        return response.json()

    def get_user(self, user_id: str, auth: Optional[str] = None) -> dict[str, Any]:
        """Get user by ID."""
        token = auth or self._admin_token
        response = self._request(
            method="GET",
            path=f"/api/v1/users/{user_id}",
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def update_user(
        self,
        user_id: str,
        email: Optional[str] = None,
        username: Optional[str] = None,
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Update user.

        Note: API requires currentUserId query parameter.
        """
        token = auth or self._admin_token

        # Get current user ID from token context (using admin user ID as fallback)
        # For now, we'll pass the user_id being updated as currentUserId
        payload = {}
        if email:
            payload["email"] = email
        if username:
            payload["username"] = username

        # API expects currentUserId as query parameter
        response = self._client.request(
            method="PUT",
            url=f"/api/v1/users/{user_id}",
            json=payload,
            headers={
                "Authorization": f"Bearer {token}",
                "Content-Type": "application/json",
            },
        )
        response.raise_for_status()
        return response.json()

    def get_user_roles(self, user_id: str, auth: Optional[str] = None) -> list[str]:
        """Get user roles."""
        token = auth or self._admin_token
        response = self._request(
            method="GET",
            path=f"/api/v1/users/{user_id}/roles",
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def update_user_roles(
        self, user_id: str, roles: list[str], auth: Optional[str] = None
    ) -> list[str]:
        """Update user roles."""
        token = auth or self._admin_token
        response = self._request(
            method="PUT",
            path=f"/api/v1/users/{user_id}/roles",
            json_data={"roles": roles},
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def get_feature(
        self, feature_id: str, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Get feature by ID."""
        token = auth or self._admin_token
        response = self._request(
            method="GET",
            path=f"/api/v1/features/{feature_id}",
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def update_feature(
        self,
        feature_id: str,
        default_value: Optional[str] = None,
        description: Optional[str] = None,
        is_active: Optional[bool] = None,
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Update feature."""
        token = auth or self._admin_token
        payload = {}
        if default_value is not None:
            payload["defaultValue"] = default_value
        if description is not None:
            payload["description"] = description
        if is_active is not None:
            payload["isActive"] = is_active

        response = self._request(
            method="PUT",
            path=f"/api/v1/features/{feature_id}",
            json_data=payload,
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def delete_feature(self, feature_id: str, auth: Optional[str] = None) -> None:
        """Delete feature."""
        token = auth or self._admin_token
        response = self._request(
            method="DELETE",
            path=f"/api/v1/features/{feature_id}",
            auth=token,
        )
        response.raise_for_status()

    def get_metric(self, metric_id: str, auth: Optional[str] = None) -> dict[str, Any]:
        """Get metric by ID."""
        token = auth or self._admin_token
        response = self._request(
            method="GET",
            path=f"/api/v1/metrics/{metric_id}",
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def update_metric(
        self,
        metric_id: str,
        description: Optional[str] = None,
        dsl_expression: Optional[str] = None,
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Update metric."""
        token = auth or self._admin_token
        payload = {}
        if description is not None:
            payload["description"] = description
        if dsl_expression is not None:
            payload["dslExpression"] = dsl_expression

        response = self._request(
            method="PUT",
            path=f"/api/v1/metrics/{metric_id}",
            json_data=payload,
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def delete_metric(self, metric_id: str, auth: Optional[str] = None) -> None:
        """Delete metric."""
        token = auth or self._admin_token
        response = self._request(
            method="DELETE",
            path=f"/api/v1/metrics/{metric_id}",
            auth=token,
        )
        response.raise_for_status()

    def get_review_group(
        self, group_id: str, auth: Optional[str] = None
    ) -> dict[str, Any]:
        """Get review group by ID."""
        token = auth or self._admin_token
        response = self._request(
            method="GET",
            path=f"/api/v1/review-groups/{group_id}",
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def update_review_group(
        self,
        group_id: str,
        name: Optional[str] = None,
        quorum_size: Optional[int] = None,
        description: Optional[str] = None,
        auth: Optional[str] = None,
    ) -> dict[str, Any]:
        """Update review group."""
        token = auth or self._admin_token
        payload = {}
        if name is not None:
            payload["name"] = name
        if quorum_size is not None:
            payload["quorumSize"] = quorum_size
        if description is not None:
            payload["description"] = description

        response = self._request(
            method="PUT",
            path=f"/api/v1/review-groups/{group_id}",
            json_data=payload,
            auth=token,
        )
        response.raise_for_status()
        return response.json()

    def delete_review_group(self, group_id: str, auth: Optional[str] = None) -> None:
        """Delete review group."""
        token = auth or self._admin_token
        response = self._request(
            method="DELETE",
            path=f"/api/v1/review-groups/{group_id}",
            auth=token,
        )
        response.raise_for_status()

    def close(self) -> None:
        """Close the HTTP connection."""
        self._client.close()
