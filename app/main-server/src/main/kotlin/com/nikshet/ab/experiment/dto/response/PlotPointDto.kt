package com.nikshet.ab.experiment.dto.response

import java.time.ZonedDateTime

data class PlotPointDto(
    val timestamp: ZonedDateTime,
    val value: Double,
    val sampleSize: Long,
)
