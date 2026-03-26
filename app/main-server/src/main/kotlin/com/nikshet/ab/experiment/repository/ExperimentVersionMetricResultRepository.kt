package com.nikshet.ab.experiment.repository

import com.nikshet.ab.experiment.entity.ExperimentVersionMetricResultEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface ExperimentVersionMetricResultRepository : JpaRepository<ExperimentVersionMetricResultEntity, UUID> {
    fun findAllByExperimentVersionId(experimentVersionId: UUID): List<ExperimentVersionMetricResultEntity>

    fun existsByExperimentVersionIdAndMetricIdAndVariantId(
        experimentVersionId: UUID,
        metricId: UUID,
        variantId: UUID,
    ): Boolean

    fun deleteAllByExperimentVersionId(experimentVersionId: UUID)
}
