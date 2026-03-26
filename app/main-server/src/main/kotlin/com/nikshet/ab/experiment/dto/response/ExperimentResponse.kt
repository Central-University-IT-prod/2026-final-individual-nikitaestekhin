package com.nikshet.ab.experiment.dto.response

import com.nikshet.ab.experiment.domain.Experiment
import com.nikshet.ab.experiment.domain.ExperimentVersion
import java.time.ZonedDateTime
import java.util.*

data class ExperimentResponse(
    val id: UUID,
    val featureKey: String,
    val name: String,
    val ownerId: UUID,
    val currentVersionId: UUID?,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
)

fun Experiment.toResponse(): ExperimentResponse =
    ExperimentResponse(
        id = id,
        featureKey = featureKey,
        name = name,
        ownerId = ownerId,
        currentVersionId = currentVersionId,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

data class ExperimentVersionResponse(
    val id: UUID,
    val experimentId: UUID,
    val versionNumber: Int,
    val status: String,
    val audiencePercentage: Int,
    val targetingDslRaw: String?,
    val guardrailDslRaw: String?,
    val guardrailCheckFrequencySec: Int?,
    val guardrailWindowSec: Int?,
    val metricIds: List<UUID>,
    val reviewGroupId: UUID?,
    val quorumSizeAtSubmission: Int?,
    val submittedForReviewAt: ZonedDateTime?,
    val approvedAt: ZonedDateTime?,
    val declinedAt: ZonedDateTime?,
    val startedAt: ZonedDateTime?,
    val pausedAt: ZonedDateTime?,
    val completedAt: ZonedDateTime?,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
    val completionDecision: String? = null,
    val winnerVariantId: UUID? = null,
    val completionComment: String? = null,
    val metricsCalculatedAt: ZonedDateTime? = null,
    val featureFlagUpdatedAt: ZonedDateTime? = null,
    val metricResults: List<ExperimentMetricResultResponse> = emptyList(),
)

fun ExperimentVersion.toResponse(): ExperimentVersionResponse =
    ExperimentVersionResponse(
        id = id,
        experimentId = experimentId,
        versionNumber = versionNumber,
        status = status.name,
        audiencePercentage = audiencePercentage,
        targetingDslRaw = targetingDslRaw,
        guardrailDslRaw = guardrailDslRaw,
        guardrailCheckFrequencySec = guardrailCheckFrequencySec,
        guardrailWindowSec = guardrailWindowSec,
        metricIds = metricIds,
        reviewGroupId = reviewGroupId,
        quorumSizeAtSubmission = quorumSizeAtSubmission,
        submittedForReviewAt = submittedForReviewAt,
        approvedAt = approvedAt,
        declinedAt = declinedAt,
        startedAt = startedAt,
        pausedAt = pausedAt,
        completedAt = completedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        completionDecision = completionDecision?.name,
        winnerVariantId = winnerVariantId,
        completionComment = completionComment,
        metricsCalculatedAt = metricsCalculatedAt,
        featureFlagUpdatedAt = featureFlagUpdatedAt,
        metricResults = metricResults.map { it.toResponse() },
    )
