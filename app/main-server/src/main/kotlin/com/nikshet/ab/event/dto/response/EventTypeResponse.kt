package com.nikshet.ab.event.dto.response

import com.fasterxml.jackson.annotation.JsonFormat
import java.time.ZonedDateTime
import java.util.UUID

data class EventTypeResponse(
    val id: UUID,
    val eventKey: String,
    val name: String,
    val description: String?,
    val validationSchema: Map<String, Any>,
    val isActive: Boolean,
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
    val createdAt: ZonedDateTime,
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
    val updatedAt: ZonedDateTime,
)
