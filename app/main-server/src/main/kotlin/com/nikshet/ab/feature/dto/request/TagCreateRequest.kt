package com.nikshet.ab.feature.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class TagCreateRequest(
    @field:NotBlank(message = "Tag name cannot be blank")
    @field:Pattern(
        regexp = "^[a-zA-Z0-9_]*$",
        message = "Tag must contain only letters, numbers, and underscores",
    )
    @field:Size(max = 64, message = "Tag name must be at most 64 characters")
    val tagName: String,
    @field:Size(max = 1024, message = "Description must be at most 1024 characters")
    val description: String? = null,
)
