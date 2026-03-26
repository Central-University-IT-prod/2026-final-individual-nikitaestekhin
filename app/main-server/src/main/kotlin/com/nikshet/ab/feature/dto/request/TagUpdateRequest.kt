package com.nikshet.ab.feature.dto.request

import jakarta.validation.constraints.Size

data class TagUpdateRequest(
    @field:Size(max = 1024, message = "Description must be at most 1024 characters")
    val description: String? = null,
)
