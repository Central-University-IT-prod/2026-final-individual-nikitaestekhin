package com.nikshet.ab.experiment.dto.response

import com.nikshet.ab.experiment.dto.common.TimeRangeDto
import java.util.UUID

data class ExperimentMetricsTimeSeriesResponse(
    val experimentId: UUID,
    val versionId: Int,
    val timeRange: TimeRangeDto,
    val metrics: List<MetricTimeSeriesDto>,
)
