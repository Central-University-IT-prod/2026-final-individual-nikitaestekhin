package com.nikshet.ab.feature.dto.request

import com.nikshet.ab.feature.domain.FeatureFlagType
import com.nikshet.ab.feature.dto.common.FeatureTypeMetadataDto
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class FeatureCreateRequest(
    @field:NotBlank(message = "Flag key cannot be blank")
    @field:Pattern(
        regexp = "^[a-zA-Z0-9_]*$",
        message = "Feature ket must contain only letters, numbers, and underscores",
    )
    @field:Size(max = 256, message = "Flag key must be at most 256 characters")
    val featureKey: String,
    val featureType: FeatureFlagType,
    val featureTypeMetadata: FeatureTypeMetadataDto,
    @field:NotBlank(message = "Default value is required")
    @field:Size(min = 1, max = 256)
    val defaultValue: String,
    @field:Size(max = 1024, message = "Description must be at most 1000 characters")
    val description: String? = null,
    @field:Size(max = 10, message = "Maximum 10 tags per flag")
    val tags: List<String>? = null,
)
