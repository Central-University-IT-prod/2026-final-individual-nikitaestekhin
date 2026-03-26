"""B2 Feature Flags e2e tests."""

from __future__ import annotations

import uuid

from src.domain.models.user import UserRole
from src.domain.services.experiment_service import ExperimentService
from src.domain.services.feature_service import FeatureService
from src.domain.services.user_service import UserService


class TestB2FeatureFlags:
    """B2. Feature Flags и выдача вариантов."""

    def test_b2_1_default_value_when_no_experiment(
        self,
        user_service: UserService,
        feature_service: FeatureService,
    ):
        """B2-1: Система должна возвращать `default`, если активного эксперимента нет."""
        # Create feature
        feature = feature_service.create_feature(
            feature_key=f"feature_b2_1_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create test user
        user_data = {
            "sub_id": str(uuid.uuid4()),
            "session_id": str(uuid.uuid4()),
            "request_data": {
                "version": 1,
                "user": {"age": 27, "country": "RU"},
            },
        }

        # Check that default value is returned
        for _ in range(100):
            user_data["sub_id"] = str(uuid.uuid4())
            feature_value = feature_service.get_feature_value(
                feature_key=feature.feature_key,
                user_data=user_data,
            )
            assert feature_value.value == "DEFAULT"

    def test_b2_2_user_not_matching_targeting(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B2-2: Система должна возвращать `default`, если пользователь не проходит правило участия."""
        # Create experimenter
        experimenter = user_service.create_user(
            roles=[UserRole.EXPERIMENTER],
        )
        token = user_service.get_token(experimenter.email)

        # Setup reviewer group
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])
        reviewer_token = user_service.get_token(reviewer.email)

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
            feature_key=f"feature_b2_2_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create experiment with age > 30 targeting
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name=f"Experiment for feature {feature.feature_key} for user age > 30",
            audience_percentage=30,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="g.user.age > 30",
            auth=token,
        )

        # Get current version and submit for review
        version = experiment_service.get_current_version(experiment.id, auth=token)
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=token
        )
        experiment_service.submit_review_decision(
            experiment.id, version.version_number, "APPROVE", auth=reviewer_token
        )
        experiment_service.start_experiment(experiment.id, auth=token)

        # Test with users age 27 (should not match targeting)
        has_non_default = False
        for _ in range(100):
            user_data = {
                "sub_id": str(uuid.uuid4()),
                "session_id": str(uuid.uuid4()),
                "request_data": {
                    "version": 1,
                    "user": {"age": 27, "country": "RU"},
                },
            }
            feature_value = feature_service.get_feature_value(
                feature_key=feature.feature_key,
                user_data=user_data,
            )
            has_non_default = has_non_default or (feature_value.value != "DEFAULT")

        assert has_non_default is False

    def test_b2_3_user_matching_targeting(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B2-3: Система должна возвращать variant, если эксперимент применим."""
        # Create experimenter
        experimenter = user_service.create_user(
            roles=[UserRole.EXPERIMENTER],
        )
        token = user_service.get_token(experimenter.email)

        # Setup reviewer group
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])
        reviewer_token = user_service.get_token(reviewer.email)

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
            feature_key=f"feature_b2_3_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create experiment with 100% audience
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name=f"Experiment for feature {feature.feature_key} for user age > 30",
            audience_percentage=100,  # 100% audience to ensure everyone gets in
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="",  # Empty targeting - everyone is eligible
            auth=token,
        )

        # Get current version and submit for review
        version = experiment_service.get_current_version(experiment.id, auth=token)
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=token
        )
        experiment_service.submit_review_decision(
            experiment.id, version.version_number, "APPROVE", auth=reviewer_token
        )
        experiment_service.start_experiment(experiment.id, auth=token)

        # Test with users age 43 (should match targeting)
        has_non_default = False
        for _ in range(100):
            user_data = {
                "sub_id": str(uuid.uuid4()),
                "session_id": str(uuid.uuid4()),
                "request_data": {
                    "version": 1,
                    "user": {"age": 43, "country": "RU"},
                },
            }
            feature_value = feature_service.get_feature_value(
                feature_key=feature.feature_key,
                user_data=user_data,
            )
            has_non_default = has_non_default or (feature_value.value != "DEFAULT")

        assert has_non_default is True

    def test_b2_4_deterministic_behavior(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B2-4: Система должна быть детерминированной при неизменной конфигурации."""
        # Create experimenter
        experimenter = user_service.create_user(
            roles=[UserRole.EXPERIMENTER],
        )
        token = user_service.get_token(experimenter.email)

        # Setup reviewer group
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])
        reviewer_token = user_service.get_token(reviewer.email)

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
            feature_key=f"feature_b2_4_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create experiment with 30% audience
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name=f"Experiment for feature {feature.feature_key}",
            audience_percentage=30,  # 30% audience
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="",  # Empty targeting
            auth=token,
        )

        # Activate experiment
        version = experiment_service.get_current_version(experiment.id, auth=token)
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=token
        )
        experiment_service.submit_review_decision(
            experiment.id, version.version_number, "APPROVE", auth=reviewer_token
        )
        experiment_service.start_experiment(experiment.id, auth=token)

        # Find default and non-default users
        user_with_default = None
        user_without_default = None
        user_without_default_variant = None

        for _ in range(100):
            user_data = {
                "sub_id": str(uuid.uuid4()),
                "session_id": str(uuid.uuid4()),
                "request_data": {
                    "version": 1,
                    "user": {"age": 43, "country": "RU"},
                },
            }
            feature_value = feature_service.get_feature_value(
                feature_key=feature.feature_key,
                user_data=user_data,
            )
            if feature_value.value == "DEFAULT":
                user_with_default = user_data["sub_id"]
            else:
                user_without_default = user_data["sub_id"]
                user_without_default_variant = feature_value.value

        assert user_with_default is not None
        assert user_without_default is not None

        # Verify determinism - same user should get same value
        for _ in range(100):
            # Default user
            user_data = {
                "sub_id": user_with_default,
                "session_id": str(uuid.uuid4()),
                "request_data": {
                    "version": 1,
                    "user": {"age": 43, "country": "RU"},
                },
            }
            feature_value = feature_service.get_feature_value(
                feature_key=feature.feature_key,
                user_data=user_data,
            )
            assert feature_value.value == "DEFAULT"

            # Non-default user
            user_data = {
                "sub_id": user_without_default,
                "session_id": str(uuid.uuid4()),
                "request_data": {
                    "version": 1,
                    "user": {"age": 43, "country": "RU"},
                },
            }
            feature_value = feature_service.get_feature_value(
                feature_key=feature.feature_key,
                user_data=user_data,
            )
            assert feature_value.value == user_without_default_variant

    def test_b2_5_variant_weights(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B2-5: Система должна учитывать веса вариантов в раздаче."""
        # Create experimenter
        experimenter = user_service.create_user(
            roles=[UserRole.EXPERIMENTER],
        )
        token = user_service.get_token(experimenter.email)

        # Setup reviewer group
        reviewer = user_service.create_user(roles=[UserRole.APPROVER])
        reviewer_token = user_service.get_token(reviewer.email)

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
            feature_key=f"feature_b2_5_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT",
        )

        # Create experiment with 30% audience, 50/50 variant split
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name=f"Experiment for feature {feature.feature_key}",
            audience_percentage=30,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="",  # Empty targeting
            auth=token,
        )

        # Activate experiment
        version = experiment_service.get_current_version(experiment.id, auth=token)
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=token
        )
        experiment_service.submit_review_decision(
            experiment.id, version.version_number, "APPROVE", auth=reviewer_token
        )
        experiment_service.start_experiment(experiment.id, auth=token)

        # Count variant distribution
        iters = 1000
        variants_count = {"DEFAULT": 0, "a": 0, "b": 0}

        for _ in range(iters):
            user_data = {
                "sub_id": str(uuid.uuid4()),
                "session_id": str(uuid.uuid4()),
                "request_data": {
                    "version": 1,
                    "user": {"age": 43, "country": "RU"},
                },
            }
            feature_value = feature_service.get_feature_value(
                feature_key=feature.feature_key,
                user_data=user_data,
            )
            variants_count[feature_value.value] += 1

        # Expected: 70% DEFAULT, 15% a, 15% b (with tolerance for statistical variation)
        tolerance = 0.25  # 25% tolerance for random variation
        expected_default = iters * 0.7
        expected_a = iters * 0.15
        expected_b = iters * 0.15

        assert (
            abs(variants_count["DEFAULT"] - expected_default) / expected_default
            < tolerance
        )
        assert abs(variants_count["a"] - expected_a) / expected_a < tolerance
        assert abs(variants_count["b"] - expected_b) / expected_b < tolerance
