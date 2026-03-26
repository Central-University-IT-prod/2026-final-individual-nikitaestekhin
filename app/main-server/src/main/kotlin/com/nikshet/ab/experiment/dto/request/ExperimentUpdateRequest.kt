package com.nikshet.ab.experiment.dto.request

import java.util.*

data class ExperimentUpdateRequest(
    val audiencePercentage: Int?,
    val variants: List<VariantRequest>?,
    val targetingDslRaw: String?,
    val guardrailDslRaw: String?,
    val guardrailCheckFrequencySec: Int?,
    val guardrailWindowSec: Int?,
    val metricIds: List<UUID>?,
    val durationSeconds: Long,
)
