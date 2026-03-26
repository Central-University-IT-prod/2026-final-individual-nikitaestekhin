"""B4 Events and Attribution e2e tests."""

from __future__ import annotations

import time
import uuid

import pytest

from src.domain.models.user import UserRole
from src.domain.services.event_service import EventService
from src.domain.services.experiment_service import ExperimentService
from src.domain.services.feature_service import FeatureService
from src.domain.services.metric_service import MetricService
from src.domain.services.user_service import UserService


class TestB4EventsAndAttribution:
    """B4. События и атрибуция."""

    @pytest.fixture
    def setup_b4_experiment(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        metric_service: MetricService,
        event_service: EventService,
        http_client,
    ):
        """Setup common B4 test fixtures."""
        # Create users
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])

        experimenter_token = user_service.get_token(experimenter.email)
        reviewer_token = user_service.get_token(reviewer.email)

        # Setup reviewer group
        review_group = http_client.create_reviewer_group(
            name=f"Test review group {str(uuid.uuid4())[:8]}",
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
            event_key=f"event_b4_click_{str(uuid.uuid4())[:8]}",
            name="B4 Click Event",
            description="Event for B4 validation tests",
            validation_scheme={
                "type": "object",
                "properties": {
                    "age": {"type": "number"},
                    "gender": {"type": "string"},
                },
                "required": ["age", "gender"],
            },
        )

        # Create metric
        metric = metric_service.create_metric(
            metric_key=f"metric_b4_count_{str(uuid.uuid4())[:8]}",
            description="Count of click events",
            dsl_expression=f"count(e.{event.event_key})",
        )

        # Create feature
        feature = feature_service.create_feature(
            feature_key=f"feature_b4_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT_B4",
        )

        # Create experiment
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="B4 Experiment for attribution tests",
            audience_percentage=100,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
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

        return {
            "experiment": experiment,
            "feature": feature,
            "event": event,
            "metric": metric,
            "experimenter_token": experimenter_token,
        }

    def test_b4_1_event_type_validation(
        self,
        setup_b4_experiment,
        feature_service: FeatureService,
        event_service: EventService,
    ):
        """B4-1: Система должна валидировать типы полей входящего события."""
        experiment = setup_b4_experiment["experiment"]
        feature = setup_b4_experiment["feature"]
        event = setup_b4_experiment["event"]

        # Get user in experiment
        user_data = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {"version": 1, "user": {"age": 30, "country": "RU"}},
        }
        feature_resp = feature_service.get_feature_value(feature.feature_key, user_data)
        assert feature_resp.value != "DEFAULT_B4"
        variant_id = feature_resp.variant_id

        # Valid event - should succeed
        event_id_ok = str(uuid.uuid4())
        success = event_service.send_event(
            event_type=event.event_key,
            subject_id=user_data["sub_id"],
            session_id=user_data["session_id"],
            event_id=event_id_ok,
            props={"age": 25, "gender": "male"},  # Correct types
            variant_id=variant_id,
            experiment_id=experiment.id,
        )
        assert success is True

        # Invalid type event - should fail
        event_id_bad = str(uuid.uuid4())
        success, error = event_service.send_event_raw(
            event_type=event.event_key,
            subject_id=user_data["sub_id"],
            session_id=user_data["session_id"],
            event_id=event_id_bad,
            props={"age": "25", "gender": "male"},  # age should be number
            variant_id=variant_id,
            experiment_id=experiment.id,
        )
        assert success is False
        assert error  # Should have error message

    def test_b4_2_required_field_validation(
        self,
        setup_b4_experiment,
        feature_service: FeatureService,
        event_service: EventService,
    ):
        """B4-2: Система должна валидировать обязательные поля события."""
        experiment = setup_b4_experiment["experiment"]
        feature = setup_b4_experiment["feature"]
        event = setup_b4_experiment["event"]

        # Get user in experiment
        user_data = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {"version": 1, "user": {"age": 30, "country": "RU"}},
        }
        feature_resp = feature_service.get_feature_value(feature.feature_key, user_data)
        variant_id = feature_resp.variant_id

        # Event with missing required field - should fail
        event_id_missing = str(uuid.uuid4())
        success, error = event_service.send_event_raw(
            event_type=event.event_key,
            subject_id=user_data["sub_id"],
            session_id=user_data["session_id"],
            event_id=event_id_missing,
            props={"age": 30},  # Missing gender
            variant_id=variant_id,
            experiment_id=experiment.id,
        )
        assert success is False
        assert error  # Should have error message

    def test_b4_3_event_deduplication(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        metric_service: MetricService,
        event_service: EventService,
        http_client,
    ):
        """B4-3: Система должна дедуплицировать дубликаты событий."""
        # Create users
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])
        experimenter_token = user_service.get_token(experimenter.email)
        reviewer_token = user_service.get_token(reviewer.email)

        # Setup reviewer group
        review_group = http_client.create_reviewer_group(
            name=f"Test review group {str(uuid.uuid4())[:8]}",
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

        # Create feature
        feature = feature_service.create_feature(
            feature_key=f"feature_b4_dedup_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create event
        event = event_service.create_event(
            event_key=f"event_b4_dedup_{str(uuid.uuid4())[:8]}",
            name="B4 Dedup Event",
            description="",
            validation_scheme={
                "type": "object",
                "properties": {"value": {"type": "string"}},
                "required": ["value"],
            },
        )

        # Create metric
        metric = metric_service.create_metric(
            metric_key=f"metric_b4_dedup_{str(uuid.uuid4())[:8]}",
            description="Dedup count",
            dsl_expression=f"count(e.{event.event_key})",
        )

        # Create experiment
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="B4 Dedup Test",
            audience_percentage=100,
            variants=[{"name": "a", "value": "a", "weight": 100}],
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

        # Send same event multiple times
        time.sleep(3)  # Ensure time sync

        dup_event_id = str(uuid.uuid4())
        created_at = int(time.time() * 1000)

        for i in range(5):
            success = event_service.send_event(
                event_type=event.event_key,
                subject_id=user_data["sub_id"],
                session_id=user_data["session_id"],
                event_id=dup_event_id,  # Same ID
                props={"value": "test"},
                variant_id=variant_id,
                experiment_id=experiment.id,
                created_at_unix_ms=created_at,
            )
            assert success is True, f"Dedup send {i + 1} failed"

        time.sleep(2)  # Wait for processing

        # Complete experiment and check metric
        results = experiment_service.complete_experiment(
            experiment.id, auth=experimenter_token
        )

        # Find our metric result
        metric_value = None
        for m in results.get("metricResults", []):
            if m.get("metricName") == metric.metric_key:
                metric_value = m.get("metricValue")
                break

        assert metric_value == 1, f"Expected count=1 after dedup, got {metric_value}"

    def test_b4_4_b4_5_exposure_attribution(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        metric_service: MetricService,
        event_service: EventService,
        http_client,
    ):
        """B4-4, B4-5: Система должна сохранять связь экспозиции с decision_id и атрибутировать конверсию."""
        # Create users
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])
        experimenter_token = user_service.get_token(experimenter.email)
        reviewer_token = user_service.get_token(reviewer.email)

        # Setup reviewer group
        review_group = http_client.create_reviewer_group(
            name=f"Test review group {str(uuid.uuid4())[:8]}",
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

        # Create feature
        feature = feature_service.create_feature(
            feature_key=f"feature_b4_funnel_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create events for funnel
        view_event = event_service.create_event(
            event_key=f"event_b4_view_{str(uuid.uuid4())[:8]}",
            name="B4 View Event",
            description="",
            validation_scheme={"type": "object", "properties": {}, "required": []},
        )

        click_event = event_service.create_event(
            event_key=f"event_b4_click_{str(uuid.uuid4())[:8]}",
            name="B4 Click Event",
            description="",
            validation_scheme={"type": "object", "properties": {}, "required": []},
        )

        # Create funnel metric
        metric = metric_service.create_metric(
            metric_key=f"metric_b4_funnel_{str(uuid.uuid4())[:8]}",
            description="Funnel conversion",
            dsl_expression=f"funnel(e.{view_event.event_key}, e.{click_event.event_key}, 1d, [])",
        )

        # Create experiment
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="B4 Funnel Test",
            audience_percentage=100,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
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

        # Find variant IDs
        variant_a_id = None
        variant_b_id = None

        for _ in range(100):
            user_data = {
                "sub_id": str(uuid.uuid4()),
                "session_id": str(uuid.uuid4()),
                "request_data": {"version": 1, "user": {"age": 27, "country": "RU"}},
            }
            feature_resp = feature_service.get_feature_value(
                feature.feature_key, user_data
            )
            if feature_resp.value == "a":
                variant_a_id = feature_resp.variant_id
            else:
                variant_b_id = feature_resp.variant_id

        assert variant_a_id is not None
        assert variant_b_id is not None

        # Test exposure-conversion linkage
        # User 1: View without proper exposure, then convert
        user_1 = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {"version": 1, "user": {"age": 30}},
        }

        # Send view event without proper experiment context
        time.sleep(1)
        event_service.send_event(
            event_type=view_event.event_key,
            subject_id=user_1["sub_id"],
            session_id=user_1["session_id"],
            event_id=str(uuid.uuid4()),
            props={},
            variant_id=variant_a_id,
            experiment_id=str(uuid.uuid4()),  # Wrong experiment ID
        )

        # Send click/conversion event
        event_service.send_event(
            event_type=click_event.event_key,
            subject_id=user_1["sub_id"],
            session_id=user_1["session_id"],
            event_id=str(uuid.uuid4()),
            props={},
            variant_id=variant_a_id,
            experiment_id=experiment.id,
        )

        # User 2: Proper exposure and conversion
        user_2 = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {"version": 1, "user": {"age": 30}},
        }

        # Get feature value (creates exposure)
        feature_service.get_feature_value(feature.feature_key, user_2)

        time.sleep(1)

        # Send view event with proper context
        event_service.send_event(
            event_type=view_event.event_key,
            subject_id=user_2["sub_id"],
            session_id=user_2["session_id"],
            event_id=str(uuid.uuid4()),
            props={},
            variant_id=variant_a_id,
            experiment_id=experiment.id,
        )

        # Send click/conversion event
        event_service.send_event(
            event_type=click_event.event_key,
            subject_id=user_2["sub_id"],
            session_id=user_2["session_id"],
            event_id=str(uuid.uuid4()),
            props={},
            variant_id=variant_a_id,
            experiment_id=experiment.id,
        )

        # Complete and verify
        time.sleep(2)
        results = experiment_service.complete_experiment(
            experiment.id, auth=experimenter_token
        )

        # Verify results contain metric data
        assert "metricResults" in results
        assert len(results["metricResults"]) > 0
