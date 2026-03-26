package com.nikshet.ab.notification.dto.request

import com.nikshet.ab.notification.domain.NotificationChannelDomain
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

data class NotificationChannelCreateRequest(
    @field:NotNull(message = "Channel type is required")
    var type: NotificationChannelDomain.ChannelType,
    @field:NotBlank(message = "Address cannot be blank")
    @field:Size(max = 255, message = "Address must be at most 255 characters")
    val address: String,
    @field:Size(max = 255, message = "Name must be at most 255 characters")
    val name: String? = null,
    val isActive: Boolean = true,
)
