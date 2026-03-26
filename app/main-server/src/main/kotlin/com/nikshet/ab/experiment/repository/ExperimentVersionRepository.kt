package com.nikshet.ab.experiment.repository

import com.nikshet.ab.experiment.entity.ExperimentVersionEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface ExperimentVersionRepository : JpaRepository<ExperimentVersionEntity, UUID> {
    fun findByExperimentIdOrderByVersionNumberDesc(experimentId: UUID): List<ExperimentVersionEntity>

    fun findByExperimentIdAndVersionNumber(
        experimentId: UUID,
        versionNumber: Int,
    ): ExperimentVersionEntity?

    @Query(
        """
        SELECT ev FROM ExperimentVersionEntity ev
        WHERE ev.experiment.ownerId = :ownerId
        AND ev.status = 'IN_REVIEW'
        AND ev.reviewGroup.id = :groupId
    """,
    )
    fun findInReviewByOwnerAndReviewGroup(
        @Param("ownerId") ownerId: UUID,
        @Param("groupId") groupId: UUID,
    ): List<ExperimentVersionEntity>

    fun findByExperimentIdAndVersionNumberAndStatus(
        experimentId: UUID,
        versionNumber: Int,
        status: String,
    ): ExperimentVersionEntity?

    @Query(
        """
        SELECT ev FROM ExperimentVersionEntity ev
        LEFT JOIN FETCH ev.variants v
        WHERE ev.id = :id
    """,
    )
    fun findByIdWithVariants(
        @Param("id") id: UUID,
    ): Optional<ExperimentVersionEntity>

    @Query(
        """
        SELECT ev FROM ExperimentVersionEntity ev 
        JOIN FETCH ev.metricResults 
        WHERE ev.id = :id
    """,
    )
    fun findByIdWithMetricResults(
        @Param("id") id: UUID,
    ): Optional<ExperimentVersionEntity>

    fun findFirstByExperimentIdOrderByVersionNumberDesc(experimentId: UUID): ExperimentVersionEntity?
}
