"""B3 Experiment Lifecycle e2e tests."""

from __future__ import annotations

import uuid

from src.domain.models.user import UserRole
from src.domain.services.experiment_service import ExperimentService
from src.domain.services.feature_service import FeatureService
from src.domain.services.user_service import UserService


class TestB3ExperimentLifecycle:
    """B3. Эксперименты: жизненный цикл и ревью."""

    def _setup_reviewer_group(self, user_service, http_client, experimenter):
        """Setup reviewer group for experiment."""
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

        return reviewer, reviewer_token, review_group

    def test_b3_1_draft_to_in_review_transition(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B3-1: Система должна поддерживать переход draft -> in_review."""
        # Create experimenter
        experimenter = user_service.create_user(
            roles=[UserRole.EXPERIMENTER],
        )
        token = user_service.get_token(experimenter.email)

        # Setup reviewer group
        reviewer, reviewer_token, review_group = self._setup_reviewer_group(
            user_service, http_client, experimenter
        )

        # Create feature
        feature = feature_service.create_feature(
            feature_key=f"feature_b3_1_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT_B3",
        )

        # Create experiment
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="B3-1 Test Experiment draft->in_review",
            audience_percentage=20,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="",
            auth=token,
        )

        # Verify initial status is DRAFT
        version = experiment_service.get_current_version(experiment.id, auth=token)
        assert version.status.value == "DRAFT"

        # Submit for review
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=token
        )

        # Verify status changed to IN_REVIEW
        version_after = experiment_service.get_current_version(
            experiment.id, auth=token
        )
        assert version_after.status.value == "IN_REVIEW"

    def test_b3_2_in_review_to_approved_transition(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B3-2: Система должна поддерживать переход in_review -> approved."""
        # Create experimenter and reviewer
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
            feature_key=f"feature_b3_2_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT_B3",
        )

        # Create experiment
        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="B3-2 Test Experiment approval",
            audience_percentage=20,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="",
            auth=experimenter_token,
        )

        # Submit for review
        version = experiment_service.get_current_version(
            experiment.id, auth=experimenter_token
        )
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=experimenter_token
        )

        # Approve
        experiment_service.submit_review_decision(
            experiment.id,
            version.version_number,
            "APPROVE",
            auth=reviewer_token,
            comment="B3-2 Test approval",
        )

        # Verify status changed to APPROVED
        version_after = experiment_service.get_current_version(
            experiment.id, auth=experimenter_token
        )
        assert version_after.status.value == "APPROVED"

    def test_b3_3_cannot_start_without_enough_approvals(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B3-3: Система должна блокировать запуск без достаточного числа одобрений."""
        # Create experimenter and reviewers
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer1 = user_service.create_user(roles=[UserRole.APPROVER])
        reviewer2 = user_service.create_user(roles=[UserRole.APPROVER])

        experimenter_token = user_service.get_token(experimenter.email)
        reviewer1_token = user_service.get_token(reviewer1.email)
        reviewer2_token = user_service.get_token(reviewer2.email)

        # Create reviewer group with quorum size 2
        review_group = http_client.create_reviewer_group(
            name=f"Test review group {str(uuid.uuid4())[:8]}",
            quorum_size=2,
        )

        # Add members to review group
        http_client.add_experimenter_to_reviewer_group(
            experimenter_id=experimenter.id,
            reviewer_group_id=review_group["id"],
        )
        http_client.add_reviewer_to_reviewer_group(
            reviewer_id=reviewer1.id,
            reviewer_group_id=review_group["id"],
        )
        http_client.add_reviewer_to_reviewer_group(
            reviewer_id=reviewer2.id,
            reviewer_group_id=review_group["id"],
        )

        # Create feature and experiment
        feature = feature_service.create_feature(
            feature_key=f"feature_b3_3_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT_B3",
        )

        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="B3-3 Test Block Start Without Approval",
            audience_percentage=20,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="",
            auth=experimenter_token,
        )

        version = experiment_service.get_current_version(
            experiment.id, auth=experimenter_token
        )

        # Try to start without approval - should fail
        response = http_client._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment.id}/start",
            json_data={},
            auth=experimenter_token,
        )
        assert response.status_code == 400

        # Submit for review
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=experimenter_token
        )

        # Approve with only 1 reviewer - should still fail
        experiment_service.submit_review_decision(
            experiment.id,
            version.version_number,
            "APPROVE",
            auth=reviewer1_token,
        )

        response = http_client._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment.id}/start",
            json_data={},
            auth=experimenter_token,
        )
        assert response.status_code == 400

        # Approve with second reviewer
        experiment_service.submit_review_decision(
            experiment.id,
            version.version_number,
            "APPROVE",
            auth=reviewer2_token,
        )

        # Now start should succeed
        experiment_service.start_experiment(experiment.id, auth=experimenter_token)

    def test_b3_4_invalid_status_transitions_blocked(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B3-4: Система должна блокировать недопустимые переходы статусов."""
        # Create experimenter
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        experimenter_token = user_service.get_token(experimenter.email)

        # Create feature and experiment
        feature = feature_service.create_feature(
            feature_key=f"feature_b3_4_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT_B3",
        )

        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="B3-4 Test Invalid Status Transitions",
            audience_percentage=20,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="",
            auth=experimenter_token,
        )

        version = experiment_service.get_current_version(
            experiment.id, auth=experimenter_token
        )

        # Try to start experiment in DRAFT status - should fail
        response = http_client._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment.id}/start",
            json_data={},
            auth=experimenter_token,
        )
        assert response.status_code in [400, 409]

    def test_b3_5_review_policy_roles(
        self,
        user_service: UserService,
        feature_service: FeatureService,
        experiment_service: ExperimentService,
        http_client,
    ):
        """B3-5: Система должна применять политику ревью к конкретным ролям/группам."""
        # Create users
        experimenter = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        not_approver = user_service.create_user(roles=[UserRole.EXPERIMENTER])
        reviewer_not_in_group = user_service.create_user(roles=[UserRole.APPROVER])

        experimenter_token = user_service.get_token(experimenter.email)
        not_approver_token = user_service.get_token(not_approver.email)
        reviewer_not_in_group_token = user_service.get_token(
            reviewer_not_in_group.email
        )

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
            reviewer_id=experimenter.id,  # Add experimenter as reviewer for this test
            reviewer_group_id=review_group["id"],
        )

        # Create feature and experiment
        feature = feature_service.create_feature(
            feature_key=f"feature_b3_5_{str(uuid.uuid4())[:8]}",
            default_value="DEFAULT_B3",
        )

        experiment = experiment_service.create_experiment(
            feature_key=feature.feature_key,
            name="B3-5 Test Review Policy Roles",
            audience_percentage=20,
            variants=[
                {"name": "a", "value": "a", "weight": 50},
                {"name": "b", "value": "b", "weight": 50},
            ],
            targeting_dsl="",
            auth=experimenter_token,
        )

        version = experiment_service.get_current_version(
            experiment.id, auth=experimenter_token
        )

        # Submit for review
        experiment_service.submit_for_review(
            experiment.id, version.version_number, auth=experimenter_token
        )

        # Try to approve with non-approver - should fail
        response = http_client._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment.id}/versions/{version.version_number}/review",
            json_data={
                "decision": "APPROVE",
                "comment": "Unauthorized approval attempt",
            },
            auth=not_approver_token,
        )
        assert response.status_code in [401, 403]

        # Try to approve with approver not in review group - should fail
        response = http_client._request(
            method="POST",
            path=f"/api/v1/experiments/{experiment.id}/versions/{version.version_number}/review",
            json_data={
                "decision": "APPROVE",
                "comment": "Unauthorized approval attempt",
            },
            auth=reviewer_not_in_group_token,
        )
        assert response.status_code == 403

        # Verify status remains IN_REVIEW
        version_after = experiment_service.get_current_version(
            experiment.id, auth=experimenter_token
        )
        assert version_after.status.value == "IN_REVIEW"
