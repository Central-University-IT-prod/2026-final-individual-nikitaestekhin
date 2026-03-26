package com.nikshet.ab.notification.dto.response

import com.nikshet.ab.notification.domain.NotificationRuleDomain
import java.time.ZonedDateTime
import java.util.*

data class NotificationRuleResponse(
    val id: UUID,
    val name: String,
    val eventType: String?,
    val severity: NotificationRuleDomain.Severity?,
    val featureId: UUID?,
    val reviewGroupId: UUID?,
    val messageTemplate: String?,
    val rateLimit: Int?,
    val rateLimitWindowSec: Int,
    val isActive: Boolean,
    val channelIds: List<UUID>,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
) {
    companion object {
        fun fromDomain(domain: NotificationRuleDomain): NotificationRuleResponse =
            NotificationRuleResponse(
                id = domain.id,
                name = domain.name,
                eventType = domain.eventType,
                severity = domain.severity,
                featureId = domain.featureId,
                reviewGroupId = domain.reviewGroupId,
                messageTemplate = domain.messageTemplate,
                rateLimit = domain.rateLimit,
                rateLimitWindowSec = domain.rateLimitWindowSec,
                isActive = domain.isActive,
                channelIds = domain.channelIds,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt,
            )
    }
}
