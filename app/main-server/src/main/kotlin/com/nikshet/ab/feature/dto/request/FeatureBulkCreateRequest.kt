package com.nikshet.ab.feature.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size

data class FeatureBulkCreateRequest(
    @field:NotEmpty(message = "Flags list cannot be empty")
    @field:Size(max = 256, message = "Maximum 256 flags per bulk request")
    @field:Valid
    val features: List<FeatureCreateRequest>,
)
