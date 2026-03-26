package com.nikshet.ab.metrics.converter

import com.nikshet.ab.metrics.domain.MetricDomain
import com.nikshet.ab.metrics.dto.response.MetricResponse

fun MetricDomain.toResponse(): MetricResponse =
    MetricResponse(
        id = id,
        metricKey = metricKey,
        description = description,
        dslExpression = dslExpression,
        isActive = isActive,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
