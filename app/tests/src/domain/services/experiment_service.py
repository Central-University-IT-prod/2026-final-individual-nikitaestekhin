from typing import Optional, Any

from src.domain.models.experiment import (
    Experiment,
    ExperimentStatus,
    ExperimentVariant,
    ExperimentVersion,
)
from src.domain.ports.http_client import HttpClientPort


class ExperimentService:
    """Service for experiment lifecycle operations."""

    def __init__(self, http_client: HttpClientPort):
        """Initialize experiment service.

        Args:
            http_client: HTTP client adapter.
        """
        self._http_client = http_client

    def create_experiment(
        self,
        feature_key: str,
        name: str,
        audience_percentage: int,
        variants: list[dict[str, Any]],
        targeting_dsl: str = "",
        auth: Optional[str] = None,
        metrics: Optional[list[str]] = None,
    ) -> Experiment:
        """Create a new experiment.

        Args:
            feature_key: Feature key for the experiment.
            name: Experiment name.
            audience_percentage: Percentage of audience to target.
            variants: List of variant configurations.
            targeting_dsl: Targeting DSL expression.
            auth: Authentication token (uses admin token if not provided).
            metrics: Optional list of metric IDs.

        Returns:
            Created Experiment object.
        """
        response = self._http_client.create_experiment(
            feature_key=feature_key,
            name=name,
            audience_percentage=audience_percentage,
            variants=variants,
            targeting_dsl=targeting_dsl,
            auth=auth,
            metrics=metrics,
        )

        return Experiment(
            id=response["id"],
            feature_key=response["featureKey"],
            name=response["name"],
            audience_percentage=response.get(
                "audiencePercentage", response.get("audience_percentage", 0)
            ),
            variants=[
                ExperimentVariant(
                    name=v["name"],
                    value=v["value"],
                    weight=v["weight"],
                )
                for v in response.get("variants", [])
            ],
            targeting_dsl=response.get(
                "targetingDslRaw", response.get("targeting_dsl", "")
            ),
            metrics=response.get("metricIds", response.get("metrics", [])),
        )

    def get_current_version(
        self, experiment_id: str, auth: Optional[str] = None
    ) -> ExperimentVersion:
        """Get current experiment version.

        Args:
            experiment_id: Experiment ID.
            auth: Authentication token (uses admin token if not provided).

        Returns:
            Current ExperimentVersion object.
        """
        response = self._http_client.get_experiment_version(
            experiment_id=experiment_id,
            auth=auth,
        )

        return ExperimentVersion(
            version_number=response["versionNumber"],
            experiment_id=response["experimentId"],
            status=ExperimentStatus(response["status"]),
            audience_percentage=response.get(
                "audiencePercentage", response.get("audience_percentage", 0)
            ),
            variants=[
                ExperimentVariant(
                    name=v["name"],
                    value=v["value"],
                    weight=v["weight"],
                )
                for v in response.get("variants", [])
            ],
            targeting_dsl=response.get(
                "targetingDslRaw", response.get("targeting_dsl", "")
            ),
            metrics=response.get("metricIds", response.get("metrics", [])),
        )

    def submit_for_review(
        self, experiment_id: str, version_number: int, auth: str
    ) -> dict:
        """Submit experiment for review.

        Args:
            experiment_id: Experiment ID.
            version_number: Version number to submit.
            auth: Authentication token.

        Returns:
            API response.
        """
        return self._http_client.submit_for_review(
            experiment_id=experiment_id,
            version_number=version_number,
            auth=auth,
        )

    def submit_review_decision(
        self,
        experiment_id: str,
        version_number: int,
        decision: str,
        auth: str,
        comment: Optional[str] = None,
    ) -> dict:
        """Submit review decision.

        Args:
            experiment_id: Experiment ID.
            version_number: Version number.
            decision: Decision (APPROVE/REJECT).
            auth: Authentication token.

        Returns:
            API response.
        """
        return self._http_client.submit_review_decision(
            experiment_id=experiment_id,
            version_number=version_number,
            decision=decision,
            auth=auth,
            comment=comment,
        )

    def start_experiment(self, experiment_id: str, auth: str) -> dict:
        """Start an experiment.

        Args:
            experiment_id: Experiment ID.
            auth: Authentication token.

        Returns:
            API response.
        """
        return self._http_client.start_experiment(
            experiment_id=experiment_id,
            auth=auth,
        )

    def complete_experiment(self, experiment_id: str, auth: str) -> dict:
        """Complete an experiment and get results.

        Args:
            experiment_id: Experiment ID.
            auth: Authentication token.

        Returns:
            Experiment results.
        """
        return self._http_client.complete_experiment(
            experiment_id=experiment_id,
            auth=auth,
        )
