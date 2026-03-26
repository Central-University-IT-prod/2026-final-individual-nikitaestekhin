package com.nikshet.ab.feature.dto.response

import java.time.ZonedDateTime
import java.util.UUID

data class TagResponse(
    val id: UUID,
    val tagName: String,
    val description: String?,
    val createdAt: ZonedDateTime,
)
