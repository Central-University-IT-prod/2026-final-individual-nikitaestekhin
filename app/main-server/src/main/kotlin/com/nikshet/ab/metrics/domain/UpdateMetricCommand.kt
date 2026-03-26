package com.nikshet.ab.metrics.domain

import java.util.UUID

data class UpdateMetricCommand(
    val id: UUID,
    val description: String? = null,
    val isActive: Boolean? = null,
)
