package com.nikshet.ab.notification.domain

import com.nikshet.ab.notification.entity.NotificationRuleEntity
import java.time.ZonedDateTime
import java.util.*

data class NotificationRuleDomain(
    val id: UUID,
    val name: String,
    val eventType: String?,
    val severity: Severity?,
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
    enum class Severity {
        INFO,
        WARNING,
        CRITICAL,
    }

    companion object {
        fun fromEntity(
            entity: NotificationRuleEntity,
            channelIds: List<UUID> = emptyList(),
        ): NotificationRuleDomain =
            NotificationRuleDomain(
                id = entity.id!!,
                name = entity.name,
                eventType = entity.eventType,
                severity = entity.severity?.let { Severity.valueOf(it.name) },
                featureId = entity.featureId,
                reviewGroupId = entity.reviewGroupId,
                messageTemplate = entity.messageTemplate,
                rateLimit = entity.rateLimit,
                rateLimitWindowSec = entity.rateLimitWindowSec,
                isActive = entity.isActive,
                channelIds = channelIds,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
            )
    }
}
