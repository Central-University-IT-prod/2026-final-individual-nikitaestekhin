package com.nikshet.ab.notification.domain

import com.nikshet.ab.notification.entity.NotificationChannelEntity
import java.time.ZonedDateTime
import java.util.*

data class NotificationChannelDomain(
    val id: UUID,
    val type: ChannelType,
    val address: String,
    val name: String?,
    val isActive: Boolean,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
) {
    enum class ChannelType {
        TELEGRAM,
        EMAIL,
    }

    companion object {
        fun fromEntity(entity: NotificationChannelEntity): NotificationChannelDomain =
            NotificationChannelDomain(
                id = entity.id!!,
                type = ChannelType.valueOf(entity.type.name),
                address = entity.address,
                name = entity.name,
                isActive = entity.isActive,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
            )
    }
}
