package com.nikshet.ab.experiment.domain

import java.time.ZonedDateTime
import java.util.*

data class ExperimentVersion(
    val id: UUID,
    val experimentId: UUID,
    val versionNumber: Int,
    val status: ExperimentStatus,
    val audiencePercentage: Int,
    val variants: List<Variant>,
    val durationSeconds: Long,
    val targetingDslRaw: String?,
    val targetingDslCompiled: String?,
    val guardrailDslRaw: String?,
    val guardrailDslCompiled: String?,
    val guardrailCheckFrequencySec: Int?,
    val guardrailWindowSec: Int?,
    val metricIds: List<UUID>,
    val metricsDslCompiled: Map<UUID, String>,
    val reviewGroupId: UUID?,
    val quorumSizeAtSubmission: Int?,
    val submittedForReviewAt: ZonedDateTime?,
    val approvedAt: ZonedDateTime?,
    val declinedAt: ZonedDateTime?,
    val startedAt: ZonedDateTime?,
    val pausedAt: ZonedDateTime?,
    val completedAt: ZonedDateTime?,
    val archivedAt: ZonedDateTime?,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
    val completionDecision: ExperimentCompletionDecision? = null,
    val winnerVariantId: UUID? = null,
    val completionComment: String? = null,
    val metricsCalculatedAt: ZonedDateTime? = null,
    val featureFlagUpdatedAt: ZonedDateTime? = null,
    val metricResults: List<ExperimentMetricResult> = emptyList(),
)

enum class ExperimentStatus {
    DRAFT,
    IN_REVIEW,
    APPROVED,
    RUNNING,
    PAUSED,
    COMPLETED,
    ARCHIVED,
    DECLINED,
}
