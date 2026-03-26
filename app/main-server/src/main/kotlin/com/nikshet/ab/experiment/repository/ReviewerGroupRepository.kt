package com.nikshet.ab.experiment.repository

import com.nikshet.ab.experiment.entity.ReviewerGroupEntity
import com.nikshet.ab.experiment.entity.ReviewerGroupKey
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface ReviewerGroupRepository : JpaRepository<ReviewerGroupEntity, ReviewerGroupKey> {
    fun findByIdReviewerId(reviewerId: UUID): List<ReviewerGroupEntity>

    fun findByIdGroupId(groupId: UUID): List<ReviewerGroupEntity>

    @Modifying
    @Query("DELETE FROM ReviewerGroupEntity r WHERE r.id.reviewerId = :reviewerId AND r.id.groupId = :groupId")
    fun deleteByReviewerIdAndGroupId(
        @Param("reviewerId") reviewerId: UUID,
        @Param("groupId") groupId: UUID,
    )

    @Query(
        """
        SELECT reviewer
        FROM ReviewerGroupEntity reviewer
        WHERE reviewer.id.reviewerId = :reviewerId
        AND reviewer.id.groupId = :groupId
    """,
    )
    fun findByGroupAndReviewerId(
        groupId: UUID,
        reviewerId: UUID,
    ): ReviewerGroupEntity?
}
