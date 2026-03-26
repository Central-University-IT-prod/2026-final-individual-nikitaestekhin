package com.nikshet.ab.experiment.dto.request

import com.nikshet.ab.experiment.domain.ExperimentCompletionDecision
import jakarta.validation.constraints.NotBlank
import java.time.Instant
import java.util.*

data class ExperimentArchiveDecisionRequest(
    val decision: ExperimentCompletionDecision,
    val winnerVariantId: UUID? = null,
    @field:NotBlank(message = "Completion comment is required")
    val comment: String,

    val smartRollout: Boolean = false,
    val rolloutEndTime: Instant? = null
)
