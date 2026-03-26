package com.nikshet.ab.experiment.dto.response

import com.nikshet.ab.experiment.domain.ExperimentMetricResult
import java.util.*

data class ExperimentMetricResultResponse(
    val experimentVersionId: UUID,
    val metricId: UUID,
    val metricName: String,
    val variantId: UUID,
    val variantName: String,
    val metricValue: Double,
    val errorMessage: String? = null,
)

fun ExperimentMetricResult.toResponse(): ExperimentMetricResultResponse =
    ExperimentMetricResultResponse(
        experimentVersionId = experimentVersionId,
        metricId = metricId,
        metricName = metricName,
        variantId = variantId,
        variantName = variantName,
        metricValue = metricValue,
        errorMessage = errorMessage,
    )
