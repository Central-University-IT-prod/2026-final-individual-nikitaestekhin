package com.nikshet.ab.experiment.repository

import com.nikshet.ab.experiment.entity.ExperimentReviewEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface ExperimentReviewRepository : JpaRepository<ExperimentReviewEntity, UUID> {
    fun findByVersionId(versionId: UUID): List<ExperimentReviewEntity>

    fun existsByVersionIdAndReviewerId(
        versionId: UUID,
        reviewerId: UUID,
    ): Boolean

    @Query(
        """
        SELECT COUNT(r) FROM ExperimentReviewEntity r
        WHERE r.version.id = :versionId
        AND r.decision = 'APPROVE'
    """,
    )
    fun countApprovalsByVersionId(
        @Param("versionId") versionId: UUID,
    ): Long

    @Query(
        """
        SELECT COUNT(r) FROM ExperimentReviewEntity r
        WHERE r.version.id = :versionId
        AND r.decision = 'DECLINE'
    """,
    )
    fun countDeclinesByVersionId(
        @Param("versionId") versionId: UUID,
    ): Long

    @Query(
        """
        SELECT COUNT(r) FROM ExperimentReviewEntity r
        WHERE r.version.id = :versionId
        AND r.decision = 'REQUEST_CHANGES'
    """,
    )
    fun countRequestChangesByVersionId(
        @Param("versionId") versionId: UUID,
    ): Long
}
