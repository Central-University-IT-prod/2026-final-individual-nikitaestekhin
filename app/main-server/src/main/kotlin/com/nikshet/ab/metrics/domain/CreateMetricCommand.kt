package com.nikshet.ab.metrics.domain

data class CreateMetricCommand(
    val metricKey: String,
    val description: String?,
    val dslExpression: String,
)
