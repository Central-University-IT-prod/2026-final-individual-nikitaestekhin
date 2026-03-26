package com.nikshet.ab.experiment.entity

import com.nikshet.ab.experiment.domain.GroupMembership
import com.nikshet.ab.experiment.domain.MembershipRole
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import java.io.Serializable
import java.time.ZonedDateTime
import java.util.*

@Embeddable
data class ReviewerGroupKey(
    @Column(name = "reviewer_id", nullable = false)
    val reviewerId: UUID,
    @Column(name = "group_id", nullable = false)
    val groupId: UUID,
) : Serializable

@Entity
@Table(
    name = "reviewer_groups",
    indexes = [
        Index(name = "idx_rev_groups_user", columnList = "reviewer_id"),
        Index(name = "idx_rev_groups_group", columnList = "group_id"),
    ],
)
data class ReviewerGroupEntity(
    @EmbeddedId
    val id: ReviewerGroupKey,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "group_id",
        referencedColumnName = "id",
        insertable = false,
        updatable = false,
    )
    val group: ReviewGroupEntity,
    @CreationTimestamp
    @Column(name = "assigned_at", nullable = false, updatable = false)
    val assignedAt: ZonedDateTime = ZonedDateTime.now(),
    @Column(name = "assigned_by", nullable = false, columnDefinition = "uuid")
    val assignedBy: UUID,
) {
    fun toDomain(): GroupMembership =
        GroupMembership(
            userId = id.reviewerId,
            groupId = id.groupId,
            role = MembershipRole.REVIEWER,
            assignedAt = assignedAt,
            assignedBy = assignedBy,
        )

    companion object {
        fun fromDomain(
            domain: GroupMembership,
            group: ReviewGroupEntity,
        ): ReviewerGroupEntity =
            ReviewerGroupEntity(
                id =
                    ReviewerGroupKey(
                        reviewerId = domain.userId,
                        groupId = domain.groupId,
                    ),
                group = group,
                assignedAt = domain.assignedAt,
                assignedBy = domain.assignedBy,
            )
    }
}
