package com.nikshet.ab.experiment.domain

import java.time.ZonedDateTime
import java.util.*

data class ReviewGroup(
    val id: UUID,
    val name: String,
    val description: String?,
    val quorumSize: Int,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
)
