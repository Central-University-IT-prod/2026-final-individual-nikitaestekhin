package com.nikshet.ab.notification.dto.response

import com.nikshet.ab.notification.domain.NotificationChannelDomain
import java.time.ZonedDateTime
import java.util.*

data class NotificationChannelResponse(
    val id: UUID,
    val type: NotificationChannelDomain.ChannelType,
    val address: String,
    val name: String?,
    val isActive: Boolean,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
) {
    companion object {
        fun fromDomain(domain: NotificationChannelDomain): NotificationChannelResponse =
            NotificationChannelResponse(
                id = domain.id,
                type = domain.type,
                address = domain.address,
                name = domain.name,
                isActive = domain.isActive,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt,
            )
    }
}
