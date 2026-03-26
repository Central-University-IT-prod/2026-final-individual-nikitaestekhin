package com.nikshet.ab.experiment.dto.request

import jakarta.validation.constraints.Min

data class ReviewGroupUpdateRequest(
    val name: String?,
    val description: String?,
    @field:Min(value = 1, message = "Quorum size must be at least 1")
    val quorumSize: Int?,
)
