package com.nikshet.ab.experiment.dto.request

import com.nikshet.ab.experiment.domain.ReviewDecisionType
import jakarta.validation.constraints.NotNull

data class ReviewDecisionRequest(
    @field:NotNull(message = "Decision is required")
    var decision: ReviewDecisionTypeDto,
    val comment: String?,
)

enum class ReviewDecisionTypeDto {
    APPROVE,
    DECLINE,
    REQUEST_CHANGES,
}

fun ReviewDecisionTypeDto.toDomain(): ReviewDecisionType =
    when (this) {
        ReviewDecisionTypeDto.APPROVE -> ReviewDecisionType.APPROVE
        ReviewDecisionTypeDto.DECLINE -> ReviewDecisionType.DECLINE
        ReviewDecisionTypeDto.REQUEST_CHANGES -> ReviewDecisionType.REQUEST_CHANGES
    }
