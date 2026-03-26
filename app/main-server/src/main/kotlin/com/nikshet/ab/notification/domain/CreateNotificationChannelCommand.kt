package com.nikshet.ab.notification.domain

data class CreateNotificationChannelCommand(
    val type: NotificationChannelDomain.ChannelType,
    val address: String,
    val name: String?,
    val isActive: Boolean = true,
)
