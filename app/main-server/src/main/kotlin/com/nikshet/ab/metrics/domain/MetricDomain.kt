package com.nikshet.ab.metrics.domain

import java.time.ZonedDateTime
import java.util.UUID

data class MetricDomain(
    val id: UUID,
    val metricKey: String,
    val description: String?,
    val dslExpression: String,
    val compiledAst: String,
    val isActive: Boolean,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
)
