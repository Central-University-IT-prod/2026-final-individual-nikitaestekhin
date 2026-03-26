package com.nikshet.ab.experiment.entity

import jakarta.persistence.*
import java.util.*

@Entity
@Table(
    name = "experiment_variants",
    indexes = [Index(name = "idx_var_version", columnList = "experiment_version_id")],
)
class ExperimentVariantEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "experiment_version_id", nullable = false)
    var version: ExperimentVersionEntity,
    @Column(name = "name", nullable = false, length = 255)
    var name: String,
    @Column(name = "value", nullable = false, columnDefinition = "TEXT")
    var value: String,
    @Column(name = "weight", nullable = false)
    var weight: Int,
) {
    fun toDomain(): com.nikshet.ab.experiment.domain.Variant =
        com.nikshet.ab.experiment.domain.Variant(
            id = id,
            name = name,
            value = value,
            weight = weight,
        )

    companion object {
        fun fromDomain(
            domain: com.nikshet.ab.experiment.domain.Variant,
            version: ExperimentVersionEntity,
        ): ExperimentVariantEntity =
            ExperimentVariantEntity(
                id = domain.id,
                version = version,
                name = domain.name,
                value = domain.value,
                weight = domain.weight,
            )
    }
}
