package com.nikshet.ab.experiment.dto.request

import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull

data class ReviewGroupCreateRequest(
    @field:NotBlank(message = "Name is required")
    val name: String,
    val description: String?,
    @field:NotNull(message = "Quorum size is required")
    @field:Min(value = 1, message = "Quorum size must be at least 1")
    var quorumSize: Int,
)
