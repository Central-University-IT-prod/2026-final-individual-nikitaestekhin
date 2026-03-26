package com.nikshet.ab.experiment.dto.response

import java.util.UUID

data class VariantTimeSeriesDto(
    val variantId: UUID,
    val variantName: String,
    val points: List<PlotPointDto>,
)
