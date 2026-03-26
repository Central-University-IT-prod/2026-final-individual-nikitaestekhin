package com.nikshet.ab.experiment.entity

import com.nikshet.ab.experiment.domain.ReviewDecision
import com.nikshet.ab.experiment.domain.ReviewDecisionType
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import java.time.ZonedDateTime
import java.util.*

@Entity
@Table(
    name = "experiment_reviews",
    indexes = [Index(name = "idx_reviews_version", columnList = "experiment_version_id")],
)
data class ExperimentReviewEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "experiment_version_id", nullable = false)
    var version: ExperimentVersionEntity,
    @Column(name = "reviewer_id", nullable = false, columnDefinition = "uuid")
    var reviewerId: UUID,
    @Column(name = "decision", nullable = false, length = 20)
    var decision: String,
    @Column(name = "comment", columnDefinition = "TEXT")
    var comment: String? = null,
    @CreationTimestamp
    @Column(name = "decided_at", nullable = false, updatable = false)
    var decidedAt: ZonedDateTime = ZonedDateTime.now(),
) {
    fun toDomain(): ReviewDecision =
        ReviewDecision(
            id = id,
            experimentVersionId = version.id!!,
            reviewerId = reviewerId,
            decision = ReviewDecisionType.valueOf(decision),
            comment = comment,
            decidedAt = decidedAt,
        )

    companion object {
        fun fromDomain(
            domain: ReviewDecision,
            version: ExperimentVersionEntity,
        ): ExperimentReviewEntity =
            ExperimentReviewEntity(
                id = domain.id,
                version = version,
                reviewerId = domain.reviewerId,
                decision = domain.decision.name,
                comment = domain.comment,
                decidedAt = domain.decidedAt,
            )
    }
}
