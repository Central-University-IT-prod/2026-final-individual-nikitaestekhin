package com.nikshet.ab.experiment.dto.response

import com.nikshet.ab.experiment.domain.GroupMembership
import com.nikshet.ab.experiment.domain.ReviewGroup
import java.time.ZonedDateTime
import java.util.*

data class ReviewGroupResponse(
    val id: UUID,
    val name: String,
    val description: String?,
    val quorumSize: Int,
    val createdAt: ZonedDateTime,
    val updatedAt: ZonedDateTime,
)

fun ReviewGroup.toResponse(): ReviewGroupResponse =
    ReviewGroupResponse(
        id = id,
        name = name,
        description = description,
        quorumSize = quorumSize,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

data class GroupMembershipResponse(
    val userId: UUID,
    val groupId: UUID,
    val role: String,
    val assignedAt: ZonedDateTime,
    val assignedBy: UUID,
)

fun GroupMembership.toResponse(): GroupMembershipResponse =
    GroupMembershipResponse(
        userId = userId,
        groupId = groupId,
        role = role.name,
        assignedAt = assignedAt,
        assignedBy = assignedBy,
    )
