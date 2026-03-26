from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field


class MetricResult(BaseModel):
    experimentVersionId: UUID
    metricId: UUID
    metricName: str
    variantId: UUID
    variantName: str
    metricValue: float
    errorMessage: str | None = None


class ExperimentVersionData(BaseModel):
    id: UUID
    experimentId: UUID
    versionNumber: int
    status: str
    audiencePercentage: int | None = None
    targetingDslRaw: str | None = None
    guardrailDslRaw: str | None = None
    guardrailCheckFrequencySec: int | None = None
    guardrailWindowSec: int | None = None
    metricIds: list[UUID] | None = None
    reviewGroupId: UUID | None = None
    quorumSizeAtSubmission: int | None = None
    submittedForReviewAt: datetime | None = None
    approvedAt: datetime | None = None
    declinedAt: datetime | None = None
    startedAt: datetime | None = None
    pausedAt: datetime | None = None
    completedAt: datetime | None = None
    createdAt: datetime | None = None
    updatedAt: datetime | None = None
    completionDecision: str | None = None
    winnerVariantId: UUID | None = None
    completionComment: str | None = None
    metricsCalculatedAt: datetime | None = None
    featureFlagUpdatedAt: datetime | None = None
    metricResults: list[MetricResult] | None = None


class EventContext(BaseModel):
    reviewGroup: UUID | None = None
    experimentId: UUID | None = None
    featureId: UUID | None = None
    featureKey: str | None = None
    experimentName: str | None = None
    owner_id: UUID | None = None
    owner_name: str | None = None


class NotificationEvent(BaseModel):
    event_id: UUID
    event_type: str
    timestamp: datetime
    source_service: str | None = None
    severity: str | None = None
    experiment_version: ExperimentVersionData
    context: EventContext | None = None
