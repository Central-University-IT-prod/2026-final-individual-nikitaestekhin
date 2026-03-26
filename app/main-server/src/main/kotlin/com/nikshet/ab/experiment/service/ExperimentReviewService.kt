package com.nikshet.ab.experiment.service

import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.experiment.domain.ReviewDecision
import com.nikshet.ab.experiment.domain.ReviewDecisionType
import com.nikshet.ab.experiment.dto.response.toResponse
import com.nikshet.ab.experiment.entity.ExperimentReviewEntity
import com.nikshet.ab.experiment.exception.BusinessRuleViolationException
import com.nikshet.ab.experiment.repository.ExperimentReviewRepository
import com.nikshet.ab.experiment.repository.ExperimentVersionRepository
import com.nikshet.ab.experiment.repository.ReviewerGroupRepository
import com.nikshet.ab.notification.dto.message.EventContext
import com.nikshet.ab.notification.service.ExperimentEventType
import com.nikshet.ab.notification.service.NotificationEventPublisher
import com.nikshet.ab.user.service.UserService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.ZonedDateTime
import java.util.*

@Service
class ExperimentReviewService(
    private val experimentReviewRepository: ExperimentReviewRepository,
    private val experimentVersionRepository: ExperimentVersionRepository,
    private val reviewerGroupRepository: ReviewerGroupRepository,
    private val notificationEventPublisher: NotificationEventPublisher,
    private val userService: UserService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional
    fun submitReviewDecision(
        versionId: UUID,
        reviewerId: UUID,
        decision: ReviewDecisionType,
        comment: String?,
        ownerId: UUID,
    ): ReviewDecision {
        logger.info("Submitting review decision: version={}, reviewer={}, decision={}", versionId, reviewerId, decision)

        val version =
            experimentVersionRepository
                .findById(versionId)
                .orElseThrow { BusinessRuleViolationException("Experiment version not found") }

        if (version.status != "IN_REVIEW") {
            throw BusinessRuleViolationException(
                "Can only review experiments in IN_REVIEW status, current: ${version.status}",
            )
        }

        if (reviewerId == ownerId) {
            logger.warn("Self-approval attempt detected")
            throw BusinessRuleViolationException("Self-approval is not allowed")
        }

        if (experimentReviewRepository.existsByVersionIdAndReviewerId(versionId, reviewerId)) {
            logger.warn("Duplicate review submission detected")
            throw BusinessRuleViolationException("Reviewer already submitted decision for this version")
        }

        val experimentReviewGroupId = version.reviewGroup!!.id!!
        if (reviewerGroupRepository.findByGroupAndReviewerId(
                experimentReviewGroupId,
                reviewerId,
            ) == null
        ) {
            logger.warn("Reviewer access denied to group {}", experimentReviewGroupId)
            throw ServiceException("Reviewer has no access to review group", status = HttpStatus.FORBIDDEN)
        }

        val entity =
            ExperimentReviewEntity(
                version = version,
                reviewerId = reviewerId,
                decision = decision.name,
                comment = comment,
            )

        val savedEntity = experimentReviewRepository.save(entity)
        logger.trace("Review decision saved")

        val statusUpdateResult = checkAndUpdateStatus(versionId, version.reviewGroup!!.quorumSize!!)

        logger.info("Review decision processed: version={}, newStatus={}", versionId, statusUpdateResult.newStatus)

        if (statusUpdateResult.changed) {
            sendStatusChangeNotification(versionId, statusUpdateResult.newStatus)
        }

        return savedEntity.toDomain()
    }

    @Transactional
    fun checkAndUpdateStatus(
        versionId: UUID,
        quorumSize: Int,
    ): StatusUpdateResult {
        val version =
            experimentVersionRepository
                .findById(versionId)
                .orElseThrow { BusinessRuleViolationException("Experiment version not found") }

        if (version.status != "IN_REVIEW") {
            return StatusUpdateResult(oldStatus = version.status, newStatus = version.status, changed = false)
        }

        val approvals = experimentReviewRepository.countApprovalsByVersionId(versionId)
        val declines = experimentReviewRepository.countDeclinesByVersionId(versionId)
        val requestChanges = experimentReviewRepository.countRequestChangesByVersionId(versionId)

        logger.trace(
            "Checking quorum: approvals={}, declines={}, requestChanges={}",
            approvals,
            declines,
            requestChanges,
        )

        val oldStatus = version.status
        var newStatus = oldStatus
        var changed = false

        when {
            declines > 0 -> {
                newStatus = "DECLINED"
                version.status = newStatus
                version.declinedAt = ZonedDateTime.now()
                changed = true
                logger.info("Experiment declined: version={}", versionId)
            }

            requestChanges > 0 -> {
                newStatus = "DRAFT"
                version.status = newStatus
                changed = true
                logger.info("Experiment returned to draft: version={}", versionId)
            }

            approvals >= quorumSize -> {
                newStatus = "APPROVED"
                version.status = newStatus
                version.approvedAt = ZonedDateTime.now()
                changed = true
                logger.info("Experiment approved: version={}, approvals={}", versionId, approvals)
            }
        }

        if (changed) {
            experimentVersionRepository.save(version)
        }

        return StatusUpdateResult(oldStatus = oldStatus, newStatus = newStatus, changed = changed)
    }

    @Transactional
    fun autoDeclineVersion(
        versionId: UUID,
        experimenterId: UUID,
        groupId: UUID,
    ) {
        logger.info(
            "Auto-declining experiment version: version={}, group={}, experiment_id={}",
            versionId,
            groupId,
            experimenterId,
        )

        val version =
            experimentVersionRepository
                .findById(versionId)
                .orElseThrow { throw BusinessRuleViolationException("Experiment version not found") }

        version.status = "DECLINED"
        version.declinedAt = ZonedDateTime.now()

        val systemReview =
            ExperimentReviewEntity(
                version = version,
                reviewerId = UUID.fromString("00000000-0000-0000-0000-000000000000"),
                decision = ReviewDecisionType.DECLINE.name,
                comment = "Auto-declined: experimenter removed from review group '$groupId'",
            )

        experimentReviewRepository.save(systemReview)
        experimentVersionRepository.save(version)

        logger.info("Experiment version auto-declined: version={}", versionId)

        try {
            notificationEventPublisher.publishExperimentEvent(
                eventType = ExperimentEventType.EXPERIMENT_DECLINED,
                experimentVersion = version.toDomain().toResponse(),
                context = buildEventContext(version),
            )
        } catch (e: Exception) {
            logger.error("Failed to send notification for auto-decline: {}", e.message)
        }
    }

    private fun sendStatusChangeNotification(
        versionId: UUID,
        newStatus: String,
    ) {
        try {
            val version =
                experimentVersionRepository
                    .findById(versionId)
                    .orElseThrow { BusinessRuleViolationException("Experiment version not found for notification") }

            val eventType =
                when (newStatus) {
                    "APPROVED" -> ExperimentEventType.EXPERIMENT_APPROVED
                    "DECLINED" -> ExperimentEventType.EXPERIMENT_DECLINED
                    else -> return
                }

            notificationEventPublisher.publishExperimentEvent(
                eventType = eventType,
                experimentVersion = version.toDomain().toResponse(),
                context = buildEventContext(version),
            )
        } catch (e: Exception) {
            logger.error("Failed to send notification for status change to {}: {}", newStatus, e.message)
        }
    }

    private fun buildEventContext(version: com.nikshet.ab.experiment.entity.ExperimentVersionEntity): EventContext {
        val experiment = version.experiment
        val owner = userService.getUserById(experiment.ownerId).username
        return EventContext(
            reviewGroup = version.reviewGroup?.id,
            experimentId = experiment.id,
            featureId = experiment.featureId.toString(),
            featureKey = experiment.featureKey,
            experimentName = experiment.name,
            ownerId = experiment.ownerId.toString(),
            ownerName = owner,
        )
    }
}

data class StatusUpdateResult(
    val oldStatus: String,
    val newStatus: String,
    val changed: Boolean,
)
