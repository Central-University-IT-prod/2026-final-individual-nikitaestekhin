package com.nikshet.ab.experiment.entity

import com.nikshet.ab.experiment.domain.ExperimentCompletionDecision
import com.nikshet.ab.experiment.domain.ExperimentStatus
import com.nikshet.ab.experiment.domain.ExperimentVersion
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.ZonedDateTime
import java.util.*

@Entity
@Table(
    name = "experiment_versions",
)
class ExperimentVersionEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "experiment_id", nullable = false)
    var experiment: ExperimentEntity,
    @Column(name = "version_number", nullable = false)
    var versionNumber: Int,
    @Column(name = "status", nullable = false, length = 50)
    var status: String,
    @Column(name = "audience_percentage", nullable = false)
    var audiencePercentage: Int,
    @Column(name = "targeting_dsl_raw", columnDefinition = "TEXT")
    var targetingDslRaw: String? = null,
    @Column(name = "targeting_dsl_compiled", columnDefinition = "TEXT")
    var targetingDslCompiled: String? = null,
    @Column(name = "guardrail_dsl_raw", columnDefinition = "TEXT")
    var guardrailDslRaw: String? = null,
    @Column(name = "guardrail_dsl_compiled", columnDefinition = "TEXT")
    var guardrailDslCompiled: String? = null,
    @Column(name = "guardrail_check_frequency_sec")
    var guardrailCheckFrequencySec: Int? = null,
    @Column(name = "guardrail_window_sec")
    var guardrailWindowSec: Int? = null,
    @Column(name = "metric_ids", nullable = false, columnDefinition = "uuid[]")
    var metricIds: List<UUID> = emptyList(),
    @Column(name = "duration_seconds", nullable = false)
    var durationSeconds: Long,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "review_group_id", columnDefinition = "uuid")
    var reviewGroup: ReviewGroupEntity? = null,
    @Column(name = "quorum_size_at_submission")
    var quorumSizeAtSubmission: Int? = null,
    @Column(name = "submitted_for_review_at")
    var submittedForReviewAt: ZonedDateTime? = null,
    @Column(name = "approved_at")
    var approvedAt: ZonedDateTime? = null,
    @Column(name = "declined_at")
    var declinedAt: ZonedDateTime? = null,
    @Column(name = "started_at")
    var startedAt: ZonedDateTime? = null,
    @Column(name = "paused_at")
    var pausedAt: ZonedDateTime? = null,
    @Column(name = "completed_at")
    var completedAt: ZonedDateTime? = null,
    @Column(name = "archived_at")
    var archivedAt: ZonedDateTime? = null,
    @Column(name = "completion_decision", length = 50)
    var completionDecision: String? = null,
    @Column(name = "winner_variant_id", columnDefinition = "uuid")
    var winnerVariantId: UUID? = null,
    @Column(name = "completion_comment", columnDefinition = "TEXT")
    var completionComment: String? = null,
    @Column(name = "metrics_calculated_at")
    var metricsCalculatedAt: ZonedDateTime? = null,
    @Column(name = "feature_flag_updated_at")
    var featureFlagUpdatedAt: ZonedDateTime? = null,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
    @OneToMany(mappedBy = "version", cascade = [CascadeType.ALL], orphanRemoval = true)
    var variants: MutableSet<ExperimentVariantEntity> = mutableSetOf(),
    @OneToMany(mappedBy = "version", cascade = [CascadeType.ALL], orphanRemoval = true)
    var reviews: MutableSet<ExperimentReviewEntity> = mutableSetOf(),
    @OneToMany(mappedBy = "experimentVersion", cascade = [CascadeType.ALL], orphanRemoval = true)
    var metricResults: MutableSet<ExperimentVersionMetricResultEntity> = mutableSetOf(),
) {
    fun toDomain(): ExperimentVersion =
        ExperimentVersion(
            id = id!!,
            experimentId = experiment.id!!,
            versionNumber = versionNumber,
            status = ExperimentStatus.valueOf(status),
            audiencePercentage = audiencePercentage,
            variants = variants.map { it.toDomain() },
            targetingDslRaw = targetingDslRaw,
            targetingDslCompiled = targetingDslCompiled,
            guardrailDslRaw = guardrailDslRaw,
            guardrailDslCompiled = guardrailDslCompiled,
            guardrailCheckFrequencySec = guardrailCheckFrequencySec,
            guardrailWindowSec = guardrailWindowSec,
            metricIds = metricIds.toList(),
            durationSeconds = durationSeconds,
            metricsDslCompiled = emptyMap(),
            reviewGroupId = reviewGroup?.id,
            quorumSizeAtSubmission = quorumSizeAtSubmission,
            submittedForReviewAt = submittedForReviewAt,
            approvedAt = approvedAt,
            declinedAt = declinedAt,
            startedAt = startedAt,
            pausedAt = pausedAt,
            completedAt = completedAt,
            archivedAt = archivedAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            completionDecision = completionDecision?.let { ExperimentCompletionDecision.valueOf(it) },
            winnerVariantId = winnerVariantId,
            completionComment = completionComment,
            metricsCalculatedAt = metricsCalculatedAt,
            featureFlagUpdatedAt = featureFlagUpdatedAt,
            metricResults = metricResults.map { it.toDomain() },
        )

    companion object {
        fun fromDomain(
            domain: ExperimentVersion,
            experiment: ExperimentEntity,
        ): ExperimentVersionEntity =
            ExperimentVersionEntity(
                id = domain.id,
                experiment = experiment,
                versionNumber = domain.versionNumber,
                status = domain.status.name,
                audiencePercentage = domain.audiencePercentage,
                targetingDslRaw = domain.targetingDslRaw,
                targetingDslCompiled = domain.targetingDslCompiled,
                guardrailDslRaw = domain.guardrailDslRaw,
                guardrailDslCompiled = domain.guardrailDslCompiled,
                guardrailCheckFrequencySec = domain.guardrailCheckFrequencySec,
                guardrailWindowSec = domain.guardrailWindowSec,
                metricIds = domain.metricIds,
                durationSeconds = domain.durationSeconds,
                reviewGroup = domain.reviewGroupId?.let { ReviewGroupEntity(id = it) },
                quorumSizeAtSubmission = domain.quorumSizeAtSubmission,
                submittedForReviewAt = domain.submittedForReviewAt,
                approvedAt = domain.approvedAt,
                declinedAt = domain.declinedAt,
                startedAt = domain.startedAt,
                pausedAt = domain.pausedAt,
                completedAt = domain.completedAt,
                archivedAt = domain.archivedAt,
                completionDecision = domain.completionDecision?.name,
                winnerVariantId = domain.winnerVariantId,
                completionComment = domain.completionComment,
                metricsCalculatedAt = domain.metricsCalculatedAt,
                featureFlagUpdatedAt = domain.featureFlagUpdatedAt,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt,
            )
    }
}
