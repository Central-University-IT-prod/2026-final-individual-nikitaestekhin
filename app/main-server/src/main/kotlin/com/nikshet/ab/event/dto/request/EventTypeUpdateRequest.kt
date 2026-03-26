package com.nikshet.ab.event.dto.request

import jakarta.validation.constraints.Size

data class EventTypeUpdateRequest(
    @field:Size(max = 255, message = "Name must be at most 255 characters")
    val name: String? = null,
    @field:Size(max = 2000, message = "Description must be at most 2000 characters")
    val description: String? = null,
    val validationSchema: Map<String, Any>? = null,
    val isActive: Boolean? = null,
)
