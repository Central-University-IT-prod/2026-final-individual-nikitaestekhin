package com.nikshet.ab.experiment.entity

import com.nikshet.ab.experiment.domain.ExperimentMetricResult
import jakarta.persistence.*
import java.util.*

@Entity
@Table(
    name = "experiment_version_metric_results",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_version_metric_variant",
            columnNames = ["experiment_version_id", "metric_id", "variant_id"],
        ),
    ],
)
class ExperimentVersionMetricResultEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "experiment_version_id", nullable = false)
    var experimentVersion: ExperimentVersionEntity,
    @Column(name = "metric_id", nullable = false, columnDefinition = "uuid")
    var metricId: UUID,
    @Column(name = "metric_name", nullable = false, length = 255)
    var metricName: String,
    @Column(name = "variant_id", nullable = false, columnDefinition = "uuid")
    var variantId: UUID,
    @Column(name = "variant_name", nullable = false, length = 255)
    var variantName: String,
    @Column(name = "metric_value", nullable = false)
    var metricValue: Double,
    @Column(name = "error_message", columnDefinition = "TEXT")
    var errorMessage: String? = null,
) {
    fun toDomain(): ExperimentMetricResult =
        ExperimentMetricResult(
            experimentVersionId = experimentVersion.id!!,
            metricId = metricId,
            metricName = metricName,
            variantId = variantId,
            variantName = variantName,
            metricValue = metricValue,
            errorMessage = errorMessage,
        )

    companion object {
        fun fromDomain(
            domain: ExperimentMetricResult,
            experimentVersion: ExperimentVersionEntity,
        ): ExperimentVersionMetricResultEntity =
            ExperimentVersionMetricResultEntity(
                experimentVersion = experimentVersion,
                metricId = domain.metricId,
                metricName = domain.metricName,
                variantId = domain.variantId,
                variantName = domain.variantName,
                metricValue = domain.metricValue,
                errorMessage = domain.errorMessage,
            )
    }
}
