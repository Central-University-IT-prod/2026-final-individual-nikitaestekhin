package com.nikshet.ab.experiment.dto.common

import java.time.ZonedDateTime

data class TimeRangeDto(
    val startTime: ZonedDateTime,
    val endTime: ZonedDateTime,
)
