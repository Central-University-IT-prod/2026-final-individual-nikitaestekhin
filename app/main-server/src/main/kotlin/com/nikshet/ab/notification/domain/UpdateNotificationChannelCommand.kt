package com.nikshet.ab.notification.domain

import java.util.UUID

data class UpdateNotificationChannelCommand(
    val id: UUID,
    val address: String?,
    val name: String?,
    val isActive: Boolean?,
)
