package com.nikshet.ab.experiment.domain

import java.time.ZonedDateTime
import java.util.*

data class GroupMembership(
    val userId: UUID,
    val groupId: UUID,
    val role: MembershipRole,
    val assignedAt: ZonedDateTime,
    val assignedBy: UUID,
)

enum class MembershipRole {
    EXPERIMENTER,
    REVIEWER,
}
