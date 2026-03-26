package com.nikshet.ab.notification.dto.request

import com.nikshet.ab.notification.entity.NotificationRuleEntity
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size
import java.util.*

data class NotificationRuleUpdateRequest(
    @field:Size(max = 255, message = "Name must be at most 255 characters")
    val name: String? = null,
    @field:Size(max = 100, message = "Event type must be at most 100 characters")
    val eventType: String? = null,
    val severity: NotificationRuleEntity.Severity? = null,
    val featureId: UUID? = null,
    val reviewGroupId: UUID? = null,
    @field:Size(max = 10000, message = "Template must be at most 10,000 characters")
    val messageTemplate: String? = null,
    @field:Min(value = 1, message = "Rate limit must be at least 1")
    val rateLimit: Int? = null,
    @field:Min(value = 60, message = "Rate limit window must be at least 60 seconds")
    val rateLimitWindowSec: Int? = null,
    val channelIds: List<UUID>? = null,
    val isActive: Boolean? = null,
)
