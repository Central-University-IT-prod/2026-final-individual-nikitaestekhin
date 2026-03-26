package com.nikshet.ab.metrics.dto.response

import com.fasterxml.jackson.annotation.JsonFormat
import java.time.ZonedDateTime
import java.util.UUID

data class MetricResponse(
    val id: UUID,
    val metricKey: String,
    val description: String?,
    val dslExpression: String,
    val isActive: Boolean,
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
    val createdAt: ZonedDateTime,
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
    val updatedAt: ZonedDateTime,
)
