package com.nikshet.ab.metrics.dto.request

import jakarta.validation.constraints.*

data class MetricCreateRequest(
    @field:NotBlank(message = "Metric key cannot be blank")
    @field:Pattern(
        regexp = "^[a-zA-Z0-9_]+$",
        message = "Metric key must contain only letters, numbers, and underscores",
    )
    @field:Size(max = 256, message = "Metric key must be at most 256 characters")
    val metricKey: String,
    @field:Size(max = 1000, message = "Description must be at most 1000 characters")
    val description: String? = null,
    @field:NotBlank(message = "DSL expression is required")
    @field:Size(max = 10000, message = "DSL expression must be at most 10,000 characters")
    val dslExpression: String,
)
