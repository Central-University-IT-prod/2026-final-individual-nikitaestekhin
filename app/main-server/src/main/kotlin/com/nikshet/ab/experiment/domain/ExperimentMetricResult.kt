package com.nikshet.ab.experiment.domain

import java.util.*

data class ExperimentMetricResult(
    val experimentVersionId: UUID,
    val metricId: UUID,
    val metricName: String,
    val variantId: UUID,
    val variantName: String,
    val metricValue: Double,
    val errorMessage: String? = null,
)
