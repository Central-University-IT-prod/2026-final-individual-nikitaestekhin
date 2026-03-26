package com.nikshet.ab.rollout.dto.response

import java.time.Instant
import java.util.UUID

data class RolloutStatusResponse(
    val experimentId: UUID,
    val variantId: UUID,
    val isEnabled: Boolean,
    val currentPercentage: Double,
    val startTime: Instant,
    val endTime: Instant
)
