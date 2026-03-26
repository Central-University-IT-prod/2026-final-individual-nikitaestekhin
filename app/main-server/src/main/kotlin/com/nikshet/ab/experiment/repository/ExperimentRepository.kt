package com.nikshet.ab.experiment.repository

import com.nikshet.ab.experiment.entity.ExperimentEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface ExperimentRepository : JpaRepository<ExperimentEntity, UUID> {
    @Query(
        value = """
                WITH matched_ids AS (
        SELECT DISTINCT e.id
        FROM experiments e
        JOIN experiment_versions ev ON ev.experiment_id = e.id
        LEFT JOIN feature_flag_tags fft ON fft.flag_id = e.feature_id
        WHERE e.id != :excludeExperimentId
          AND (ev.status = 'RUNNING' OR ev.status = 'PAUSED')
          AND (
              e.feature_id = :featureId 
              OR fft.tag_id IN (
                  SELECT tag_id 
                  FROM feature_flag_tags 
                  WHERE flag_id = :featureId
              )
          )
    )
    SELECT e.*
    FROM experiments e
    JOIN matched_ids m ON e.id = m.id
    FOR UPDATE
        """,
        nativeQuery = true,
    )
    fun findActiveByFeatureIdOrSharedTagWithLock(
        @Param("featureId") featureId: UUID,
        @Param("excludeExperimentId") excludeExperimentId: UUID,
    ): List<ExperimentEntity>

    @Query(
        """
        SELECT e FROM ExperimentEntity e
        WHERE (:featureKey IS NULL OR e.featureKey LIKE %:featureKey%)
          AND (:ownerId IS NULL OR e.ownerId = :ownerId)
          AND (:status IS NULL OR e.currentVersionId IN 
                (SELECT v.id FROM ExperimentVersionEntity v WHERE v.experiment.id = e.id AND v.status = :status))
        """,
    )
    fun findAllWithFilters(
        @Param("featureKey") featureKey: String?,
        @Param("ownerId") ownerId: UUID?,
        @Param("status") status: String?,
        @Param("tagName") tagName: String?,
        pageable: org.springframework.data.domain.Pageable,
    ): org.springframework.data.domain.Page<ExperimentEntity>

    @Query(
        """
        SELECT COUNT(DISTINCT e.id) 
        FROM ExperimentEntity e
        WHERE e.currentVersionId IN (
            SELECT v.id 
            FROM ExperimentVersionEntity v 
            WHERE v.experiment.id = e.id 
              AND v.status IN ('RUNNING', 'PAUSED')
        )
        """,
    )
    fun countActiveExperiments(): Long
}
