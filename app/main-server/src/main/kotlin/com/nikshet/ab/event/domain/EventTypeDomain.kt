package com.nikshet.ab.event.domain

import java.time.ZonedDateTime
import java.util.UUID

data class EventTypeDomain(
    val id: UUID,
    val eventKey: String,
    val name: String,
    val description: String?,
    val validationSchema: Map<String, Any>,
    val isActive: Boolean,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
)
