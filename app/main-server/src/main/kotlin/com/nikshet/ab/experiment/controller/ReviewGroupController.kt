package com.nikshet.ab.experiment.controller

import com.nikshet.ab.auth.annotation.CurrentUser
import com.nikshet.ab.experiment.dto.request.MembershipRequest
import com.nikshet.ab.experiment.dto.request.ReviewGroupCreateRequest
import com.nikshet.ab.experiment.dto.request.ReviewGroupUpdateRequest
import com.nikshet.ab.experiment.dto.response.GroupMembershipResponse
import com.nikshet.ab.experiment.dto.response.ReviewGroupResponse
import com.nikshet.ab.experiment.dto.response.toResponse
import com.nikshet.ab.experiment.service.ReviewGroupService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
@RequestMapping("/api/v1/review-groups")
class ReviewGroupController(
    private val reviewGroupService: ReviewGroupService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @GetMapping
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun getAllGroups(): List<ReviewGroupResponse> {
        logger.trace("Listing review groups")
        return reviewGroupService.getAllGroups().map { it.toResponse() }
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter', 'Approver')")
    fun getGroupById(
        @PathVariable id: UUID,
    ): ReviewGroupResponse {
        logger.trace("Getting review group by id")
        val group = reviewGroupService.getGroupById(id)
        return group.toResponse()
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.CREATED)
    fun createGroup(
        @RequestBody request: ReviewGroupCreateRequest,
        @CurrentUser adminId: UUID,
    ): ReviewGroupResponse {
        logger.info("Creating review group: name='{}', quorum={}, admin={}", request.name, request.quorumSize, adminId)
        val group =
            reviewGroupService.createGroup(
                name = request.name,
                description = request.description,
                quorumSize = request.quorumSize,
            )
        logger.info("Review group created: id={}, name='{}'", group.id, group.name)
        return group.toResponse()
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun updateGroup(
        @PathVariable id: UUID,
        @RequestBody request: ReviewGroupUpdateRequest,
    ): ReviewGroupResponse {
        logger.info("Updating review group: id={}", id)
        val group =
            reviewGroupService.updateGroup(
                id = id,
                name = request.name,
                description = request.description,
                quorumSize = request.quorumSize,
            )
        logger.info("Review group updated: id={}", id)
        return group.toResponse()
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteGroup(
        @PathVariable id: UUID,
    ) {
        logger.info("Deleting review group: id={}", id)
        reviewGroupService.deleteGroup(id)
        logger.info("Review group deleted: id={}", id)
    }

    @PostMapping("/{id}/experimenters")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.CREATED)
    fun addExperimenter(
        @PathVariable id: UUID,
        @RequestBody request: MembershipRequest,
        @CurrentUser adminId: UUID,
    ): GroupMembershipResponse {
        logger.info("Adding experimenter to group: groupId={}, experimenterId={}, admin={}", id, request.userId, adminId)
        val membership =
            reviewGroupService.addExperimenterToGroup(
                experimenterId = request.userId,
                groupId = id,
                adminId = adminId,
            )
        logger.info("Experimenter added to group: groupId={}, userId={}", id, request.userId)
        return membership.toResponse()
    }

    @PostMapping("/{id}/reviewers")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.CREATED)
    fun addReviewer(
        @PathVariable id: UUID,
        @RequestBody request: MembershipRequest,
        @CurrentUser adminId: UUID,
    ): GroupMembershipResponse {
        logger.info("Adding reviewer to group: groupId={}, reviewerId={}, admin={}", id, request.userId, adminId)
        val membership =
            reviewGroupService.addReviewerToGroup(
                reviewerId = request.userId,
                groupId = id,
                adminId = adminId,
            )
        logger.info("Reviewer added to group: groupId={}, userId={}", id, request.userId)
        return membership.toResponse()
    }

    @DeleteMapping("/{id}/experimenters/{userId}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeExperimenter(
        @PathVariable id: UUID,
        @PathVariable userId: UUID,
        @CurrentUser adminId: UUID,
    ) {
        logger.info("Removing experimenter from group: groupId={}, experimenterId={}, admin={}", id, userId, adminId)
        reviewGroupService.removeExperimenterFromGroup(
            experimenterId = userId,
            groupId = id,
            adminId = adminId,
        )
        logger.info("Experimenter removed from group: groupId={}, userId={}", id, userId)
    }

    @DeleteMapping("/{id}/reviewers/{userId}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeReviewer(
        @PathVariable id: UUID,
        @PathVariable userId: UUID,
        @CurrentUser adminId: UUID,
    ) {
        logger.info("Removing reviewer from group: groupId={}, reviewerId={}, admin={}", id, userId, adminId)
        reviewGroupService.removeReviewerFromGroup(
            reviewerId = userId,
            groupId = id,
            adminId = adminId,
        )
        logger.info("Reviewer removed from group: groupId={}, userId={}", id, userId)
    }
}
