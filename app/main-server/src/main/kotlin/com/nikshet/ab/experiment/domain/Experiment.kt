package com.nikshet.ab.experiment.domain

import java.time.ZonedDateTime
import java.util.*

data class Experiment(
    val id: UUID,
    val featureKey: String,
    val featureId: UUID,
    val name: String,
    val ownerId: UUID,
    val currentVersionId: UUID?,
    val tags: Set<String> = emptySet(),
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
)
