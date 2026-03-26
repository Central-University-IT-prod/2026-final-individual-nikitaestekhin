package com.nikshet.ab.event.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.jetbrains.annotations.NotNull

data class EventTypeCreateRequest(
    @field:NotBlank(message = "Event key cannot be blank")
    @field:Pattern(
        regexp = "^[a-z][a-z0-9_]*$",
        message = "Event key must be lowercase snake_case (start with letter, only letters/numbers/underscores)",
    )
    @field:Size(max = 100, message = "Event key must be at most 100 characters")
    val eventKey: String,
    @field:NotBlank(message = "Name cannot be blank")
    @field:Size(max = 255, message = "Name must be at most 255 characters")
    val name: String,
    @field:Size(max = 2000, message = "Description must be at most 2000 characters")
    val description: String? = null,
    @field:NotNull
    val validationSchema: Map<String, Any>,
)
