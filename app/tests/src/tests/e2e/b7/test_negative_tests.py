"""B7: Negative tests for API error handling."""

from __future__ import annotations

import uuid

import pytest

from src.domain.models.user import UserRole
from src.domain.services.event_service import EventService
from src.domain.services.experiment_service import ExperimentService
from src.domain.services.feature_service import FeatureService
from src.domain.services.user_service import UserService


class TestFeatureNegative:
    """Negative tests for Feature API."""

    def test_get_nonexistent_feature(
        self,
        http_client,
    ):
        """Test getting a feature that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.get_feature(nonexistent_id)

        # Should raise HTTP error (404)
        assert exc_info.value.response.status_code == 404

    def test_delete_nonexistent_feature(
        self,
        http_client,
    ):
        """Test deleting a feature that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.delete_feature(nonexistent_id)

        assert exc_info.value.response.status_code == 404

    def test_update_nonexistent_feature(
        self,
        http_client,
    ):
        """Test updating a feature that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.update_feature(
                feature_id=nonexistent_id,
                default_value="NEW_VALUE",
            )

        assert exc_info.value.response.status_code == 404


class TestUserNegative:
    """Negative tests for User API."""

    def test_get_nonexistent_user(
        self,
        http_client,
    ):
        """Test getting a user that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.get_user(nonexistent_id)

        assert exc_info.value.response.status_code == 404

    def test_update_nonexistent_user(
        self,
        http_client,
    ):
        """Test updating a user that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.update_user(
                user_id=nonexistent_id,
                username="new_username",
            )

        assert exc_info.value.response.status_code == 404

    def test_update_user_roles_nonexistent_user(
        self,
        http_client,
    ):
        """Test updating roles for a user that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.update_user_roles(
                user_id=nonexistent_id,
                roles=["EXPERIMENTER"],
            )

        assert exc_info.value.response.status_code == 404

    def test_get_user_roles_nonexistent_user(
        self,
        http_client,
    ):
        """Test getting roles for a user that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.get_user_roles(nonexistent_id)

        assert exc_info.value.response.status_code == 404


class TestExperimentNegative:
    """Negative tests for Experiment API."""

    def test_create_experiment_invalid_audience_percentage(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        http_client,
    ):
        """Test creating experiment with audience_percentage > 100 returns 400."""
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        token = user_service.get_token(experimenter.email)

        feature = feature_service.create_feature(
            feature_key=f"feature_neg_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Try to create with invalid audience_percentage
        with pytest.raises(Exception) as exc_info:
            http_client.create_experiment(
                feature_key=feature.feature_key,
                name="Invalid experiment",
                audience_percentage=150,  # Invalid: > 100
                variants=[
                    {"name": "a", "value": "a", "weight": 100},
                ],
                targeting_dsl="",
                auth=token,
            )

        assert exc_info.value.response.status_code == 400

    def test_create_experiment_empty_variants(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        http_client,
    ):
        """Test creating experiment with empty variants returns 400."""
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        token = user_service.get_token(experimenter.email)

        feature = feature_service.create_feature(
            feature_key=f"feature_neg_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Try to create with empty variants
        with pytest.raises(Exception) as exc_info:
            http_client.create_experiment(
                feature_key=feature.feature_key,
                name="Invalid experiment",
                audience_percentage=100,
                variants=[],  # Invalid: empty
                targeting_dsl="",
                auth=token,
            )

        assert exc_info.value.response.status_code == 400

    def test_start_nonexistent_experiment(
        self,
        user_service: UserService,
        http_client,
    ):
        """Test starting a nonexistent experiment returns 404."""
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        token = user_service.get_token(experimenter.email)

        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client._request(
                method="POST",
                path=f"/api/v1/experiments/{nonexistent_id}/start",
                json_data={},
                auth=token,
            ).raise_for_status()

        assert exc_info.value.response.status_code == 404


class TestEventNegative:
    """Negative tests for Event API."""

    def test_send_event_invalid_json_props(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        event_service: EventService,
        http_client,
    ):
        """Test sending event with invalid JSON in props."""
        # Setup
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])
        experimenter_token = user_service.get_token(experimenter.email)
        reviewer_token = user_service.get_token(reviewer.email)

        review_group = http_client.create_reviewer_group(
            name=f"Test group {str(uuid.uuid4())[:8]}",
            quorum_size=1,
        )
        http_client.add_experimenter_to_reviewer_group(
            experimenter_id=experimenter.id,
            reviewer_group_id=review_group["id"],
        )
        http_client.add_reviewer_to_reviewer_group(
            reviewer_id=reviewer.id,
            reviewer_group_id=review_group["id"],
        )

        event = event_service.create_event(
            event_key=f"event_neg_{str(uuid.uuid4())[:8]}",
            name="Negative Test Event",
            description="Event for negative testing",
            validation_scheme={
                "type": "object",
                "properties": {"value": {"type": "string"}},
                "required": ["value"],
            },
        )

        feature = feature_service.create_feature(
            feature_key=f"feature_neg_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="Negative test experiment",
            audience_percentage=100,
            variants=[{"name": "a", "value": "a", "weight": 100}],
            targeting_dsl="",
            auth=experimenter_token,
        )

        version = experiment_service.get_current_version(
            experiment.id, auth=experimenter_token
        )
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=experimenter_token
        )
        experiment_service.submit_review_decision(
            experiment.id, version.version_number, "APPROVE", auth=reviewer_token
        )
        experiment_service.start_experiment(experiment.id, auth=experimenter_token)

        user_data = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {"version": 1, "user": {"age": 30}},
        }
        feature_resp = feature_service.get_feature_value(feature.feature_key, user_data)
        variant_id = feature_resp.variant_id

        # Send event - props should be valid JSON (handled by service)
        # The negative test here is for schema validation
        success, error = event_service.send_event_raw(
            event_type=event.event_key,
            subject_id=user_data["sub_id"],
            session_id=user_data["session_id"],
            event_id=str(uuid.uuid4()),
            props={"value": 123},  # Invalid: number instead of string
            variant_id=variant_id,
            experiment_id=experiment.id,
        )

        assert success is False
        assert error != ""

    def test_send_event_nonexistent_experiment(
        self,
        user_service: UserService,
        event_service: EventService,
        http_client,
    ):
        """Test sending event with nonexistent experiment_id."""
        # Create event type
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        experimenter_token = user_service.get_token(experimenter.email)

        event = event_service.create_event(
            event_key=f"event_neg_{str(uuid.uuid4())[:8]}",
            name="Negative Test Event",
            description="Event for negative testing",
            validation_scheme={
                "type": "object",
                "properties": {},
                "required": [],
            },
        )

        # Send event with nonexistent experiment_id
        # This should still succeed as experiment_id is optional for validation
        success, error = event_service.send_event_raw(
            event_type=event.event_key,
            subject_id=str(uuid.uuid4()),
            session_id=str(uuid.uuid4()),
            event_id=str(uuid.uuid4()),
            props={},
            variant_id=str(uuid.uuid4()),
            experiment_id=str(uuid.uuid4()),  # Nonexistent
        )

        # Event may succeed (validation passes) but attribution will fail
        # The API should handle this gracefully
        assert success is True or "experiment" not in error.lower()


class TestMetricNegative:
    """Negative tests for Metric API."""

    def test_get_nonexistent_metric(
        self,
        http_client,
    ):
        """Test getting a metric that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.get_metric(nonexistent_id)

        assert exc_info.value.response.status_code == 404

    def test_delete_nonexistent_metric(
        self,
        http_client,
    ):
        """Test deleting a metric that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.delete_metric(nonexistent_id)

        assert exc_info.value.response.status_code == 404

    def test_update_nonexistent_metric(
        self,
        http_client,
    ):
        """Test updating a metric that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.update_metric(
                metric_id=nonexistent_id,
                description="New description",
            )

        assert exc_info.value.response.status_code == 404


class TestReviewGroupNegative:
    """Negative tests for Review Group API."""

    def test_get_nonexistent_review_group(
        self,
        http_client,
    ):
        """Test getting a review group that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.get_review_group(nonexistent_id)

        assert exc_info.value.response.status_code == 404

    def test_delete_nonexistent_review_group(
        self,
        http_client,
    ):
        """Test deleting a review group that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.delete_review_group(nonexistent_id)

        assert exc_info.value.response.status_code == 404

    def test_update_nonexistent_review_group(
        self,
        http_client,
    ):
        """Test updating a review group that doesn't exist returns 404."""
        nonexistent_id = str(uuid.uuid4())

        with pytest.raises(Exception) as exc_info:
            http_client.update_review_group(
                group_id=nonexistent_id,
                name="New name",
            )

        assert exc_info.value.response.status_code == 404


class TestAuthNegative:
    """Negative tests for Authentication."""

    def test_login_wrong_password(
        self,
        user_service: UserService,
        http_client,
    ):
        """Test login with wrong password returns 401."""
        user = user_service.create_user(roles=[UserRole.EXPERIMENTER])

        with pytest.raises(Exception) as exc_info:
            http_client.login(user.email, "wrong_password")

        assert exc_info.value.response.status_code == 401

    def test_login_nonexistent_user(
        self,
        http_client,
    ):
        """Test login with nonexistent user returns 401."""
        with pytest.raises(Exception) as exc_info:
            http_client.login("nonexistent@example.com", "password")

        assert exc_info.value.response.status_code == 401

    def test_request_without_token(
        self,
        settings,
    ):
        """Test making request without auth token returns 401/403."""
        from src.adapters.http import HttpClientAdapter

        # Create client without token
        client = HttpClientAdapter(
            base_url=settings.api_base_url,
            timeout=settings.api_timeout,
            admin_token=None,
        )

        with pytest.raises(Exception) as exc_info:
            client._request(
                method="GET",
                path="/api/v1/features",
            ).raise_for_status()

        assert exc_info.value.response.status_code in [401, 403]

        client.close()
