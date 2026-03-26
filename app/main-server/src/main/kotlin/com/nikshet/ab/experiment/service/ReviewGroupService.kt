package com.nikshet.ab.experiment.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.experiment.domain.GroupMembership
import com.nikshet.ab.experiment.domain.ReviewGroup
import com.nikshet.ab.experiment.entity.*
import com.nikshet.ab.experiment.exception.BusinessRuleViolationException
import com.nikshet.ab.experiment.repository.ExperimentVersionRepository
import com.nikshet.ab.experiment.repository.ExperimenterGroupRepository
import com.nikshet.ab.experiment.repository.ReviewGroupRepository
import com.nikshet.ab.experiment.repository.ReviewerGroupRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.*

@Service
class ReviewGroupService(
    private val reviewGroupRepository: ReviewGroupRepository,
    private val experimenterGroupRepository: ExperimenterGroupRepository,
    private val reviewerGroupRepository: ReviewerGroupRepository,
    private val experimentVersionRepository: ExperimentVersionRepository,
    private val experimentReviewService: ExperimentReviewService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun getAllGroups(): List<ReviewGroup> {
        logger.trace("Listing review groups")
        return reviewGroupRepository.findAll().map { it.toDomain() }
    }

    @Transactional(readOnly = true)
    fun getGroupById(id: UUID): ReviewGroup {
        logger.trace("Getting review group by id")
        val entity =
            reviewGroupRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Review group with id '$id' not found") }
        logger.trace("Review group retrieved")
        return entity.toDomain()
    }

    @Transactional(readOnly = true)
    fun getGroupsForExperimenter(experimenterId: UUID): List<ReviewGroup> {
        logger.trace("Fetching groups for experimenter")
        return experimenterGroupRepository
            .findByIdExperimenterId(experimenterId)
            .map { it.group.toDomain() }
    }

    @Transactional(readOnly = true)
    fun getGroupsForReviewer(reviewerId: UUID): List<ReviewGroup> {
        logger.trace("Fetching groups for reviewer")
        return reviewerGroupRepository
            .findByIdReviewerId(reviewerId)
            .map { it.group.toDomain() }
    }

    @Transactional(readOnly = true)
    fun getReviewConfig(experimenterId: UUID): ReviewConfig {
        logger.trace("Resolving review config for experimenter")
        val explicitGroups = getGroupsForExperimenter(experimenterId)

        return if (explicitGroups.isNotEmpty()) {
            if (explicitGroups.size > 1) {
                logger.warn("Experimenter assigned to multiple groups, using first")
            }

            val group = explicitGroups.first()
            ReviewConfig(
                groupId = group.id,
                quorumSize = group.quorumSize,
                reviewers = getReviewersForGroup(group.id),
            )
        } else {
            logger.warn("No explicit group found, using fallback")
            val fallback =
                reviewGroupRepository.findByName("DEFAULT_REVIEW_GROUP")
                    ?: throw BusinessRuleViolationException("Fallback review group not configured")

            ReviewConfig(
                groupId = fallback.id!!,
                quorumSize = fallback.quorumSize!!,
                reviewers = getReviewersForGroup(fallback.id!!),
            )
        }
    }

    @Transactional(readOnly = true)
    fun getReviewersForGroup(groupId: UUID): List<UUID> = reviewerGroupRepository.findByIdGroupId(groupId).map { it.id.reviewerId }

    @Transactional
    fun createGroup(
        name: String,
        description: String?,
        quorumSize: Int,
    ): ReviewGroup {
        logger.info("Creating review group: name='{}', quorum={}", name, quorumSize)

        if (reviewGroupRepository.existsByName(name)) {
            logger.warn("Review group creation failed: name '{}' already exists", name)
            throw BusinessRuleViolationException("Review group with name '$name' already exists")
        }

        val entity =
            ReviewGroupEntity(
                name = name,
                description = description,
                quorumSize = quorumSize,
            )

        val savedEntity = reviewGroupRepository.save(entity)
        logger.info("Review group created: id={}, name='{}'", savedEntity.id, name)
        return savedEntity.toDomain()
    }

    @Transactional
    fun updateGroup(
        id: UUID,
        name: String?,
        description: String?,
        quorumSize: Int?,
    ): ReviewGroup {
        logger.info("Updating review group: id={}", id)

        val entity =
            reviewGroupRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Review group with id '$id' not found") }

        name?.let {
            if (it != entity.name && reviewGroupRepository.existsByName(it)) {
                logger.warn("Review group update failed: name '{}' already exists", it)
                throw BusinessRuleViolationException("Review group with name '$it' already exists")
            }
            entity.name = it
        }
        description?.let { entity.description = it }
        quorumSize?.let { entity.quorumSize = it }

        val updatedEntity = reviewGroupRepository.save(entity)
        logger.info("Review group updated: id={}, name='{}'", updatedEntity.id, updatedEntity.name)
        return updatedEntity.toDomain()
    }

    @Transactional
    fun deleteGroup(id: UUID) {
        logger.info("Deleting review group: id={}", id)

        if (!reviewGroupRepository.existsById(id)) {
            logger.warn("Review group deletion failed: id '{}' not found", id)
            throw EntityNotFoundException("Review group with id '$id' not found")
        }

        reviewGroupRepository.deleteById(id)
        logger.info("Review group deleted: id={}", id)
    }

    @Transactional
    fun addExperimenterToGroup(
        experimenterId: UUID,
        groupId: UUID,
        adminId: UUID,
    ): GroupMembership {
        logger.info("Adding experimenter to group: userId={}, groupId={}, admin={}", experimenterId, groupId, adminId)

        val key = ExperimenterGroupKey(experimenterId, groupId)
        if (experimenterGroupRepository.existsById(key)) {
            logger.warn("Adding experimenter failed: already in group")
            throw BusinessRuleViolationException("Experimenter already in this group")
        }

        val existingGroups = experimenterGroupRepository.findByIdExperimenterId(experimenterId)
        if (existingGroups.isNotEmpty()) {
            val existingGroupIds = existingGroups.map { it.group.id }
            logger.warn("Adding experimenter failed: already in groups {}", existingGroupIds)
            throw BusinessRuleViolationException(
                "Experimenter can only be in ONE review group. " +
                    "Currently in groups: $existingGroupIds. " +
                    "Remove from existing groups before adding to new one.",
            )
        }

        val group =
            reviewGroupRepository
                .findById(groupId)
                .orElseThrow { EntityNotFoundException("Review group with id '$groupId' not found") }

        val entity =
            ExperimenterGroupEntity(
                id = key,
                group = group,
                assignedBy = adminId,
            )

        experimenterGroupRepository.save(entity)
        logger.info("Experimenter added to group: userId={}, groupId={}", experimenterId, groupId)
        return entity.toDomain()
    }

    @Transactional
    fun removeExperimenterFromGroup(
        experimenterId: UUID,
        groupId: UUID,
        adminId: UUID,
    ) {
        logger.info("Removing experimenter from group: userId={}, groupId={}, admin={}", experimenterId, groupId, adminId)

        val key = ExperimenterGroupKey(experimenterId, groupId)
        if (!experimenterGroupRepository.existsById(key)) {
            logger.warn("Removing experimenter failed: not in group")
            throw EntityNotFoundException("Experimenter not in this group")
        }

        val pendingVersions =
            experimentVersionRepository.findInReviewByOwnerAndReviewGroup(
                experimenterId,
                groupId,
            )

        for (version in pendingVersions) {
            logger.warn("Auto-declining version {} due to experimenter removal", version.id)
            experimentReviewService.autoDeclineVersion(version.id!!, experimenterId, groupId)
        }

        experimenterGroupRepository.deleteByExperimenterIdAndGroupId(experimenterId, groupId)
        logger.info("Experimenter removed from group: userId={}, groupId={}", experimenterId, groupId)
    }

    @Transactional
    fun addReviewerToGroup(
        reviewerId: UUID,
        groupId: UUID,
        adminId: UUID,
    ): GroupMembership {
        logger.info("Adding reviewer to group: userId={}, groupId={}, admin={}", reviewerId, groupId, adminId)

        val key = ReviewerGroupKey(reviewerId, groupId)
        if (reviewerGroupRepository.existsById(key)) {
            logger.warn("Adding reviewer failed: already in group")
            throw BusinessRuleViolationException("Reviewer already in this group")
        }

        val group =
            reviewGroupRepository
                .findById(groupId)
                .orElseThrow { EntityNotFoundException("Review group with id '$groupId' not found") }

        val entity =
            ReviewerGroupEntity(
                id = key,
                group = group,
                assignedBy = adminId,
            )

        reviewerGroupRepository.save(entity)
        logger.info("Reviewer added to group: userId={}, groupId={}", reviewerId, groupId)
        return entity.toDomain()
    }

    @Transactional
    fun removeReviewerFromGroup(
        reviewerId: UUID,
        groupId: UUID,
        adminId: UUID,
    ) {
        logger.info("Removing reviewer from group: userId={}, groupId={}, admin={}", reviewerId, groupId, adminId)

        val key = ReviewerGroupKey(reviewerId, groupId)
        if (!reviewerGroupRepository.existsById(key)) {
            logger.warn("Removing reviewer failed: not in group")
            throw EntityNotFoundException("Reviewer not in this group")
        }

        reviewerGroupRepository.deleteByReviewerIdAndGroupId(reviewerId, groupId)
        logger.info("Reviewer removed from group: userId={}, groupId={}", reviewerId, groupId)
    }
}

data class ReviewConfig(
    val groupId: UUID,
    val quorumSize: Int,
    val reviewers: List<UUID>,
)
