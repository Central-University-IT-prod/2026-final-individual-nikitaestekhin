package com.nikshet.ab.experiment.dto.request

import jakarta.validation.constraints.Min
import org.jetbrains.annotations.NotNull
import java.time.ZonedDateTime

data class ExperimentMetricsTimeSeriesRequest(
    @field:NotNull
    var startTime: ZonedDateTime,
    @field:NotNull
    var endTime: ZonedDateTime,
    @field:NotNull
    val bucketUnit: BucketUnit,
    @field:Min(1)
    val bucketValue: Int,
)

enum class BucketUnit {
    MINUTE,
    HOUR,
    DAY,
    WEEK,
}
