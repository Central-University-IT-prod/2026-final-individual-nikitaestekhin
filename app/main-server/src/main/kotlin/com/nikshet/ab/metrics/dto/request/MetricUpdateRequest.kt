package com.nikshet.ab.metrics.dto.request

import jakarta.validation.constraints.Size

data class MetricUpdateRequest(
    @field:Size(max = 1000, message = "Description must be at most 1000 characters")
    val description: String? = null,
    val isActive: Boolean? = null,
)
