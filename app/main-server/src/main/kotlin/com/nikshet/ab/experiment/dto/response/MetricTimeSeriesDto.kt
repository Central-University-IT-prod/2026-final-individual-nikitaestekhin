package com.nikshet.ab.experiment.dto.response

import java.util.UUID

data class MetricTimeSeriesDto(
    val metricId: UUID,
    val metricName: String,
    val variantResults: List<VariantTimeSeriesDto>,
)
