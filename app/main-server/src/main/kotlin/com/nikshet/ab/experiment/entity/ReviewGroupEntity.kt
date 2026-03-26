package com.nikshet.ab.experiment.entity

import com.nikshet.ab.experiment.domain.ReviewGroup
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.ZonedDateTime
import java.util.*

@Entity
@Table(name = "review_groups")
data class ReviewGroupEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @Column(name = "name", nullable = false, unique = true, length = 255)
    var name: String? = null,
    @Column(name = "description", columnDefinition = "TEXT")
    var description: String? = null,
    @Column(name = "quorum_size", nullable = false)
    var quorumSize: Int? = null,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
    @OneToMany(mappedBy = "group", cascade = [CascadeType.ALL], orphanRemoval = true)
    var experimenters: MutableSet<ExperimenterGroupEntity> = mutableSetOf(),
    @OneToMany(mappedBy = "group", cascade = [CascadeType.ALL], orphanRemoval = true)
    var reviewers: MutableSet<ReviewerGroupEntity> = mutableSetOf(),
) {
    fun toDomain(): ReviewGroup =
        ReviewGroup(
            id = id!!,
            name = name!!,
            description = description,
            quorumSize = quorumSize!!,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    companion object {
        fun fromDomain(domain: ReviewGroup): ReviewGroupEntity =
            ReviewGroupEntity(
                id = domain.id,
                name = domain.name,
                description = domain.description,
                quorumSize = domain.quorumSize,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt,
            )
    }
}
