"""B6: Batch Operations tests."""

from __future__ import annotations

import uuid

from src.domain.models.user import UserRole
from src.domain.services.event_service import EventService
from src.domain.services.experiment_service import ExperimentService
from src.domain.services.feature_service import FeatureService
from src.domain.services.user_service import UserService


class TestBatchOperations:
    """Tests for batch operations (gRPC)."""

    def test_get_feature_values_batch(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """Test getting multiple feature values in a single batch request."""
        # Create experimenter and reviewer
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])

        experimenter_token = user_service.get_token(experimenter.email)
        reviewer_token = user_service.get_token(reviewer.email)

        # Setup reviewer group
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

        # Create multiple features
        feature_keys = []
        for i in range(5):
            feature = feature_service.create_feature(
                feature_key=f"feature_batch_{i}_{str(uuid.uuid4())[:8]}",
                default_value=f"DEFAULT_{i}",
            )
            feature_keys.append(feature.feature_key)

        # Create experiment for first feature
        experiment = experiment_service.create_experiment(
            feature_key=feature_keys[0],
            name="Batch test experiment",
            audience_percentage=100,
            variants=[
                {"name": "a", "value": "A", "weight": 50},
                {"name": "b", "value": "B", "weight": 50},
            ],
            targeting_dsl="",
            auth=experimenter_token,
        )

        # Activate experiment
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

        # Create test user
        user_data = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {"version": 1, "user": {"age": 30, "country": "RU"}},
        }

        # Get all feature values in a single batch request
        feature_values = feature_service.get_feature_values(
            feature_keys=feature_keys,
            user_data=user_data,
        )

        # Verify all features returned
        assert len(feature_values) == 5
        for key in feature_keys:
            assert key in feature_values
            assert feature_values[key].value is not None

        # Verify first feature has experiment data (since it has active experiment)
        first_feature_value = feature_values[feature_keys[0]]
        assert first_feature_value.value in ["DEFAULT_0", "A", "B"]
        # Should have variant info if user is in experiment
        if first_feature_value.value != "DEFAULT_0":
            assert first_feature_value.variant_id is not None
            assert first_feature_value.experiment_id is not None

        # Verify other features return default values
        for i in range(1, 5):
            assert feature_values[feature_keys[i]].value == f"DEFAULT_{i}"

    def test_send_events_batch(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        event_service: EventService,
        metric_service,
        http_client,
    ):
        """Test sending multiple events in a single batch request."""
        # Create users
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])

        experimenter_token = user_service.get_token(experimenter.email)
        reviewer_token = user_service.get_token(reviewer.email)

        # Setup reviewer group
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

        # Create event type
        event = event_service.create_event(
            event_key=f"event_batch_{str(uuid.uuid4())[:8]}",
            name="Batch Event",
            description="Event for batch testing",
            validation_scheme={
                "type": "object",
                "properties": {
                    "value": {"type": "number"},
                },
                "required": ["value"],
            },
        )

        # Create metric
        metric = metric_service.create_metric(
            metric_key=f"metric_batch_{str(uuid.uuid4())[:8]}",
            description="Batch count metric",
            dsl_expression=f"count(e.{event.event_key})",
        )

        # Create feature
        feature = feature_service.create_feature(
            feature_key=f"feature_batch_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create experiment
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="Batch experiment",
            audience_percentage=100,
            variants=[
                {"name": "a", "value": "a", "weight": 100},
            ],
            targeting_dsl="",
            auth=experimenter_token,
            metrics=[metric.id],
        )

        # Activate experiment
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

        # Get user in experiment
        user_data = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {"version": 1, "user": {"age": 30}},
        }
        feature_resp = feature_service.get_feature_value(feature.feature_key, user_data)
        variant_id = feature_resp.variant_id

        # Prepare batch of events
        batch_events = []
        for i in range(10):
            batch_events.append(
                {
                    "event_type": event.event_key,
                    "subject_id": user_data["sub_id"],
                    "session_id": user_data["session_id"],
                    "event_id": str(uuid.uuid4()),
                    "props": {"value": i},
                    "variant_id": variant_id,
                    "experiment_id": experiment.id,
                }
            )

        # Send batch
        response = event_service.send_events_batch(batch_events)

        # Verify batch response
        assert response.total_count == 10
        assert response.valid_count == 10
        assert response.invalid_count == 0
        assert len(response.errors) == 0

    def test_send_events_batch_with_invalid(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        event_service: EventService,
        metric_service,
        http_client,
    ):
        """Test batch events with some invalid events."""
        # Create users
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])

        experimenter_token = user_service.get_token(experimenter.email)
        reviewer_token = user_service.get_token(reviewer.email)

        # Setup reviewer group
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

        # Create event type with required field validation
        event = event_service.create_event(
            event_key=f"event_batch_val_{str(uuid.uuid4())[:8]}",
            name="Batch Validation Event",
            description="Event for batch validation testing",
            validation_scheme={
                "type": "object",
                "properties": {
                    "value": {"type": "number"},
                },
                "required": ["value"],
            },
        )

        # Create feature
        feature = feature_service.create_feature(
            feature_key=f"feature_batch_val_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create experiment
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="Batch validation experiment",
            audience_percentage=100,
            variants=[
                {"name": "a", "value": "a", "weight": 100},
            ],
            targeting_dsl="",
            auth=experimenter_token,
        )

        # Activate experiment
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

        # Get user in experiment
        user_data = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {"version": 1, "user": {"age": 30}},
        }
        feature_resp = feature_service.get_feature_value(feature.feature_key, user_data)
        variant_id = feature_resp.variant_id

        # Wait for event schema to propagate
        import time

        time.sleep(1)

        # Prepare batch with mix of valid and invalid events
        batch_events = []
        # Valid events
        for i in range(5):
            batch_events.append(
                {
                    "event_type": event.event_key,
                    "subject_id": user_data["sub_id"],
                    "session_id": user_data["session_id"],
                    "event_id": str(uuid.uuid4()),
                    "props": {"value": i},  # Valid - has required field
                    "variant_id": variant_id,
                    "experiment_id": experiment.id,
                }
            )

        # Invalid events (missing required field)
        for i in range(3):
            batch_events.append(
                {
                    "event_type": event.event_key,
                    "subject_id": user_data["sub_id"],
                    "session_id": user_data["session_id"],
                    "event_id": str(uuid.uuid4()),
                    "props": {},  # Invalid - missing required "value" field
                    "variant_id": variant_id,
                    "experiment_id": experiment.id,
                }
            )

        # Send batch
        response = event_service.send_events_batch(batch_events)

        # Verify batch response - all events should be processed
        assert response.total_count == 8
        # Valid events should pass, invalid should fail schema validation
        assert response.valid_count == 5
        assert response.invalid_count == 3
        assert len(response.errors) == 3

        # Verify errors have proper structure
        for error in response.errors:
            assert error.event_id is not None
            assert error.event_type == event.event_key
            assert error.reason != ""
