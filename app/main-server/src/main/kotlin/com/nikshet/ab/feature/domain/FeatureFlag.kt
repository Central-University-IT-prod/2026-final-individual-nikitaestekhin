package com.nikshet.ab.feature.domain

import java.time.ZonedDateTime
import java.util.UUID

data class FeatureFlag(
    val id: UUID,
    val featureKey: String,
    val featureType: FeatureFlagType,
    val defaultValue: String,
    val featureTypeMetadata: FeatureTypeMetadata? = null,
    val description: String?,
    val isActive: Boolean,
    val tags: Set<String> = emptySet(),
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
)
