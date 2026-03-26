package com.nikshet.ab.notification.domain

import java.util.UUID

data class UpdateNotificationRuleCommand(
    val id: UUID,
    val name: String?,
    val eventType: String?,
    val severity: NotificationRuleDomain.Severity?,
    val featureId: UUID?,
    val reviewGroupId: UUID?,
    val messageTemplate: String?,
    val rateLimit: Int?,
    val rateLimitWindowSec: Int?,
    val channelIds: List<UUID>?,
    val isActive: Boolean?,
)
