package com.nikshet.ab.experiment.entity

import com.nikshet.ab.experiment.domain.GroupMembership
import com.nikshet.ab.experiment.domain.MembershipRole
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import java.io.Serializable
import java.time.ZonedDateTime
import java.util.*

@Embeddable
data class ExperimenterGroupKey(
    @Column(name = "experimenter_id", nullable = false)
    val experimenterId: UUID,
    @Column(name = "group_id", nullable = false)
    val groupId: UUID,
) : Serializable

@Entity
@Table(
    name = "experimenter_groups",
    indexes = [
        Index(name = "idx_exp_groups_user", columnList = "experimenter_id"),
        Index(name = "idx_exp_groups_group", columnList = "group_id"),
    ],
)
data class ExperimenterGroupEntity(
    @EmbeddedId
    val id: ExperimenterGroupKey,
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
            userId = id.experimenterId,
            groupId = id.groupId,
            role = MembershipRole.EXPERIMENTER,
            assignedAt = assignedAt,
            assignedBy = assignedBy,
        )

    companion object {
        fun fromDomain(
            domain: GroupMembership,
            group: ReviewGroupEntity,
        ): ExperimenterGroupEntity =
            ExperimenterGroupEntity(
                id =
                    ExperimenterGroupKey(
                        experimenterId = domain.userId,
                        groupId = domain.groupId,
                    ),
                group = group,
                assignedAt = domain.assignedAt,
                assignedBy = domain.assignedBy,
            )
    }
}
