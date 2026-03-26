package com.nikshet.ab.experiment.domain

import java.time.ZonedDateTime
import java.util.*

data class ReviewDecision(
    val id: UUID?,
    val experimentVersionId: UUID,
    val reviewerId: UUID,
    val decision: ReviewDecisionType,
    val comment: String?,
    val decidedAt: ZonedDateTime,
)

enum class ReviewDecisionType {
    APPROVE,
    DECLINE,
    REQUEST_CHANGES,
}
