package com.nikshet.ab.experiment.entity

import com.nikshet.ab.experiment.domain.Experiment
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.ZonedDateTime
import java.util.*

@Entity
@Table(
    name = "experiments",
    indexes = [
        Index(name = "idx_exp_feature_key", columnList = "feature_key"),
        Index(name = "idx_exp_owner", columnList = "owner_id"),
        Index(name = "idx_exp_feature_id", columnList = "feature_id"),
    ],
)
data class ExperimentEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @Column(name = "feature_key", nullable = false, length = 255)
    var featureKey: String,
    @Column(name = "feature_id", nullable = false, columnDefinition = "uuid")
    var featureId: UUID,
    @Column(name = "name", nullable = false, length = 255)
    var name: String,
    @Column(name = "owner_id", nullable = false, columnDefinition = "uuid")
    var ownerId: UUID,
    @Column(name = "current_version_id", columnDefinition = "uuid")
    var currentVersionId: UUID? = null,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
    @OneToMany(mappedBy = "experiment", cascade = [CascadeType.ALL], orphanRemoval = true)
    var versions: MutableSet<ExperimentVersionEntity> = mutableSetOf(),
) {
    fun toDomain(): Experiment =
        Experiment(
            id = id!!,
            featureKey = featureKey,
            featureId = featureId,
            name = name,
            ownerId = ownerId,
            currentVersionId = currentVersionId,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    companion object {
        fun fromDomain(domain: Experiment): ExperimentEntity =
            ExperimentEntity(
                id = domain.id,
                featureKey = domain.featureKey,
                featureId = domain.featureId,
                name = domain.name,
                ownerId = domain.ownerId,
                currentVersionId = domain.currentVersionId,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt,
            )
    }
}
