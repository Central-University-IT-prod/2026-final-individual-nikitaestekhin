package com.nikshet.ab.experiment.controller

import com.nikshet.ab.auth.annotation.CurrentUser
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.experiment.domain.ExperimentStatus
import com.nikshet.ab.experiment.dto.request.*
import com.nikshet.ab.experiment.dto.response.*
import com.nikshet.ab.experiment.service.ExperimentReviewService
import com.nikshet.ab.experiment.service.ExperimentService
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
@RequestMapping("/api/v1/experiments")
class ExperimentController(
    private val experimentService: ExperimentService,
    private val experimentReviewService: ExperimentReviewService,
    @Value($$"${app.api-token}") private val systemApiToken: String,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @GetMapping
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter', 'Approver', 'Viewer')")
    fun getAllExperiments(
        @RequestParam(required = false) featureKey: String?,
        @RequestParam(required = false) ownerId: UUID?,
        @RequestParam(required = false) status: ExperimentStatus?,
        @RequestParam(required = false) tagName: String?,
        @PageableDefault(size = 20, sort = ["createdAt"]) pageable: Pageable,
    ): Page<ExperimentResponse> {
        logger.trace("Listing experiments")
        val page = experimentService.getAllExperiments(featureKey, ownerId, status, tagName, pageable)
        logger.trace("Experiments listed")
        return page.map { it.toResponse() }
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter', 'Approver', 'Viewer')")
    fun getExperimentById(
        @PathVariable id: UUID,
    ): ExperimentResponse {
        logger.trace("Getting experiment by id")
        val experiment = experimentService.getExperimentById(id)
        logger.trace("Experiment retrieved")
        return experiment.toResponse()
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter', 'Approver')")
    fun getExperimentVersions(
        @PathVariable id: UUID,
    ): List<ExperimentVersionResponse> {
        logger.trace("Getting experiment versions")
        val versions = experimentService.getExperimentVersions(id)
        logger.trace("Versions retrieved")
        return versions.map { it.toResponse() }
    }

    @GetMapping("/{id}/current-version")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter', 'Approver')")
    fun getCurrentVersion(
        @PathVariable id: UUID,
    ): ExperimentVersionResponse {
        logger.trace("Getting current experiment version")
        val version = experimentService.getCurrentVersion(id)
        logger.trace("Current version retrieved")
        return version.toResponse()
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    @ResponseStatus(HttpStatus.CREATED)
    fun createExperiment(
        @Valid @RequestBody request: ExperimentCreateRequest,
        @CurrentUser ownerId: UUID,
    ): ExperimentResponse {
        logger.info("Creating experiment: feature='{}', name='{}', owner={}", request.featureKey, request.name, ownerId)

        val experiment =
            experimentService.createExperiment(
                featureKey = request.featureKey,
                name = request.name,
                ownerId = ownerId,
                audiencePercentage = request.audiencePercentage,
                variants = request.variants.map { it.toDomain() },
                targetingDslRaw = request.targetingDslRaw,
                guardrailDslRaw = request.guardrailDslRaw,
                guardrailCheckFrequencySec = request.guardrailCheckFrequencySec,
                guardrailWindowSec = request.guardrailWindowSec,
                metricIds = request.metricIds,
                durationSeconds = request.durationSeconds,
            )

        logger.info("Experiment created: id={}, feature='{}'", experiment.id, experiment.featureKey)
        return experiment.toResponse()
    }

    @PutMapping("/{id}/versions/{versionNumber}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun updateExperiment(
        @PathVariable id: UUID,
        @PathVariable versionNumber: Int,
        @Valid @RequestBody request: ExperimentUpdateRequest,
        @CurrentUser ownerId: UUID,
    ): ExperimentVersionResponse {
        logger.info("Updating experiment: id={}, version={}, user={}", id, versionNumber, ownerId)

        val version =
            experimentService.updateExperiment(
                experimentId = id,
                versionNumber = versionNumber,
                audiencePercentage = request.audiencePercentage,
                variants = request.variants?.map { it.toDomain() },
                targetingDslRaw = request.targetingDslRaw,
                guardrailDslRaw = request.guardrailDslRaw,
                guardrailCheckFrequencySec = request.guardrailCheckFrequencySec,
                guardrailWindowSec = request.guardrailWindowSec,
                metricIds = request.metricIds,
                durationSeconds = request.durationSeconds,
                ownerId = ownerId,
            )

        logger.info("Experiment updated: id={}, newVersion={}", id, version.versionNumber)
        return version.toResponse()
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteExperiment(
        @PathVariable id: UUID,
        @CurrentUser ownerId: UUID,
    ) {
        logger.info("Deleting experiment: id={}, user={}", id, ownerId)
        experimentService.deleteExperiment(id, ownerId)
        logger.info("Experiment deleted: id={}", id)
    }

    @PostMapping("/{id}/versions/{versionNumber}/submit-review")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun submitForReview(
        @PathVariable id: UUID,
        @PathVariable versionNumber: Int,
        @CurrentUser ownerId: UUID,
    ): ExperimentVersionResponse {
        logger.info("Submitting experiment for review: id={}, version={}, user={}", id, versionNumber, ownerId)

        val version =
            experimentService.submitForReview(
                experimentId = id,
                versionNumber = versionNumber,
                ownerId = ownerId,
            )

        logger.info("Experiment submitted for review: id={}, status={}", id, version.status)
        return version.toResponse()
    }

    @PostMapping("/{id}/versions/{versionNumber}/review")
    @PreAuthorize("hasAnyAuthority('Admin', 'Approver')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun submitReviewDecision(
        @PathVariable id: UUID,
        @PathVariable versionNumber: Int,
        @Valid @RequestBody request: ReviewDecisionRequest,
        @CurrentUser reviewerId: UUID,
    ) {
        logger.info(
            "Processing review decision: id={}, version={}, user={}, decision={}",
            id,
            versionNumber,
            reviewerId,
            request.decision,
        )

        val version = experimentService.getCurrentVersion(id)
        val experiment = experimentService.getExperimentById(id)

        experimentReviewService.submitReviewDecision(
            versionId = version.id,
            reviewerId = reviewerId,
            decision = request.decision.toDomain(),
            comment = request.comment,
            ownerId = experiment.ownerId,
        )

        logger.info("Review decision recorded: id={}, version={}, decision={}", id, versionNumber, request.decision)
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun startExperiment(
        @PathVariable id: UUID,
        @CurrentUser requestedBy: UUID,
    ): ExperimentVersionResponse {
        logger.info("Starting experiment: id={}, user={}", id, requestedBy)

        val version =
            experimentService.startExperiment(
                experimentId = id,
                requestedBy = requestedBy,
            )

        logger.info("Experiment started: id={}, version={}", id, version.versionNumber)
        return version.toResponse()
    }

    @PostMapping("/{id}/pause")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun pauseExperiment(
        @PathVariable id: UUID,
        @CurrentUser requestedBy: UUID,
    ): ExperimentVersionResponse {
        logger.info("Pausing experiment: id={}, user={}", id, requestedBy)

        val version =
            experimentService.pauseExperiment(
                experimentId = id,
                requestedBy = requestedBy,
            )

        logger.info("Experiment paused: id={}, version={}", id, version.versionNumber)
        return version.toResponse()
    }

    @PostMapping("/{id}/resume")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun resumeExperiment(
        @PathVariable id: UUID,
        @CurrentUser requestedBy: UUID,
    ): ExperimentVersionResponse {
        logger.info("Resuming experiment: id={}, user={}", id, requestedBy)

        val version =
            experimentService.resumeExperiment(
                experimentId = id,
                requestedBy = requestedBy,
            )

        logger.info("Experiment resumed: id={}, version={}", id, version.versionNumber)
        return version.toResponse()
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun completeExperiment(
        @PathVariable id: UUID,
        @CurrentUser requestedBy: UUID,
        @Valid @RequestBody request: ExperimentCompleteRequest,
    ): ExperimentVersionResponse {
        logger.info("Completing experiment: id={}, user={}", id, requestedBy)

        val version =
            experimentService.completeExperiment(
                experimentId = id,
                requestedBy = requestedBy,
                comment = request.comment,
            )

        logger.info("Experiment completed: id={}, version={}", id, version.versionNumber)
        return version.toResponse()
    }

    @PostMapping("/{id}/complete-auto")
    fun completeExperimentAuto(
        @PathVariable id: UUID,
        @RequestHeader(value = "X-API-Token", required = false) apiToken: String?,
        @Valid @RequestBody request: ExperimentCompleteRequest,
    ): ExperimentVersionResponse {
        if (apiToken == null || apiToken != systemApiToken) {
            throw ServiceException("Invalid api token", HttpStatus.UNAUTHORIZED)
        }

        logger.trace("Auto-completing experiment: id={}", id)

        val version =
            experimentService.completeExperiment(
                experimentId = id,
                comment = request.comment,
                requestedBy = UUID.fromString("00000000-0000-0000-0000-000000000000"),
                isGuardRailComplete = true,
            )

        logger.trace("Experiment auto-completed: id={}, version={}", id, version.versionNumber)
        return version.toResponse()
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun archiveExperiment(
        @PathVariable id: UUID,
        @CurrentUser requestedBy: UUID,
        @Valid @RequestBody request: ExperimentArchiveDecisionRequest,
    ): ExperimentVersionResponse {
        logger.info("Archiving experiment: id={}, user={}, decision={}", id, requestedBy, request.decision)

        val version =
            experimentService.archiveExperiment(
                experimentId = id,
                requestedBy = requestedBy,
                decision = request.decision,
                winnerVariantId = request.winnerVariantId,
                comment = request.comment,
                endTime = request.rolloutEndTime,
                smartRollout = request.smartRollout 
            )

        logger.info("Experiment archived: id={}, version={}, decision={}", id, version.versionNumber, request.decision)
        return version.toResponse()
    }

    @GetMapping("/{id}/versions/{versionId}/metrics")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter', 'Approver', 'Viewer')")
    fun getExperimentVersionMetrics(
        @PathVariable id: UUID,
        @PathVariable versionId: UUID,
    ): List<ExperimentMetricResultResponse> {
        logger.trace("Fetching metrics for experiment version")
        val metricResults = experimentService.getExperimentVersionMetricResults(versionId)
        logger.trace("Metrics fetched")
        return metricResults.map { it.toResponse() }
    }

    @PostMapping("/{id}/versions/{versionNumber}/metrics/timeseries")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter', 'Approver', 'Viewer')")
    fun getExperimentVersionMetricsTimeSeries(
        @PathVariable id: UUID,
        @PathVariable versionNumber: Int,
        @Valid @RequestBody request: ExperimentMetricsTimeSeriesRequest,
    ): ExperimentMetricsTimeSeriesResponse {
        logger.trace("Fetching time series metrics")

        val timeSeriesResult =
            experimentService.getExperimentVersionMetricsTimeSeries(
                experimentId = id,
                versionNumber = versionNumber,
                request = request,
            )

        logger.trace("Time series calculated")

        return timeSeriesResult
    }
}
