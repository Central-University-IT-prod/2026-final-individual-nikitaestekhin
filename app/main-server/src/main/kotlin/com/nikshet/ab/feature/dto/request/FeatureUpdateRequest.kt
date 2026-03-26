package com.nikshet.ab.feature.dto.request

import jakarta.validation.constraints.Size

data class FeatureUpdateRequest(
    @field:Size(max = 1000, message = "Description must be at most 1000 characters")
    val description: String? = null,
    @field:Size(min = 1, max = 256, message = "Value must be at least 256 characters")
    val defaultValue: String? = null,
    val isActive: Boolean? = null,
    @field:Size(max = 100, message = "Maximum 100 tags per flag")
    val tags: List<String>? = null,
)
