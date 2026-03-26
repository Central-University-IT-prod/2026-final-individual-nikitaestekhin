package com.nikshet.ab.feature.dto.response

import com.nikshet.ab.feature.domain.FeatureFlagType
import com.nikshet.ab.feature.dto.common.FeatureTypeMetadataDto
import java.time.ZonedDateTime
import java.util.*

data class FeatureFlagResponse(
    val id: UUID,
    val featureKey: String,
    val featureType: FeatureFlagType,
    val featureTypeMetadata: FeatureTypeMetadataDto? = null,
    val defaultValue: String,
    val description: String?,
    val isActive: Boolean,
    val tags: Set<TagResponse>,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
)
