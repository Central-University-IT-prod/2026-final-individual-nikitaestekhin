package com.nikshet.ab.event.domain

import java.util.UUID

data class UpdateEventTypeCommand(
    val id: UUID,
    val name: String?,
    val description: String?,
    val validationSchema: Map<String, Any>?,
    val isActive: Boolean?,
)
