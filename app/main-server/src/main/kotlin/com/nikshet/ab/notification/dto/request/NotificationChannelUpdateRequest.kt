package com.nikshet.ab.notification.dto.request

import jakarta.validation.constraints.Size

data class NotificationChannelUpdateRequest(
    @field:Size(max = 255, message = "Address must be at most 255 characters")
    val address: String? = null,
    @field:Size(max = 255, message = "Name must be at most 255 characters")
    val name: String? = null,
    val isActive: Boolean? = null,
)
