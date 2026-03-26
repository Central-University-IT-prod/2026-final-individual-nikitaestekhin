package com.nikshet.ab.experiment.dto.request

import jakarta.validation.constraints.*
import java.util.*

data class ExperimentCreateRequest(
    @field:NotBlank(message = "Feature key is required")
    val featureKey: String,
    @field:NotBlank(message = "Name is required")
    val name: String,
    @field:NotNull(message = "Audience percentage is required")
    @field:Max(100)
    var audiencePercentage: Int,
    @field:NotNull(message = "Variants are required")
    @field:Size(min = 1, message = "At least one variant required")
    var variants: List<VariantRequest>,
    val targetingDslRaw: String?,
    val guardrailDslRaw: String?,
    val guardrailCheckFrequencySec: Int?,
    val guardrailWindowSec: Int?,
    @field:NotNull(message = "Metric IDs are required")
    var metricIds: List<UUID>,
    @field:Min(value = 1, message = "Experiment duration must be greater than 0")
    @field:Max(value = 60 * 60 * 24 * 31 * 12, message = "Experiment duration must be less than year")
    val durationSeconds: Long,
)

data class VariantRequest(
    @field:NotBlank(message = "Variant name is required")
    val name: String,
    @field:NotBlank(message = "Variant value is required")
    val value: String,
    @field:NotNull(message = "Weight is required")
    var weight: Int,
)

fun VariantRequest.toDomain(): com.nikshet.ab.experiment.domain.Variant =
    com.nikshet.ab.experiment.domain.Variant(
        id = null,
        name = name,
        value = value,
        weight = weight,
    )
