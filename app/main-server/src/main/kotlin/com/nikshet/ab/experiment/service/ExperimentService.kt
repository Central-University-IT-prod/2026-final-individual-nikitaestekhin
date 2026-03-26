package com.nikshet.ab.experiment.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.experiment.domain.*
import com.nikshet.ab.experiment.dto.common.TimeRangeDto
import com.nikshet.ab.experiment.dto.request.ExperimentMetricsTimeSeriesRequest
import com.nikshet.ab.experiment.dto.response.*
import com.nikshet.ab.experiment.entity.ExperimentEntity
import com.nikshet.ab.experiment.entity.ExperimentVariantEntity
import com.nikshet.ab.experiment.entity.ExperimentVersionEntity
import com.nikshet.ab.experiment.entity.ExperimentVersionMetricResultEntity
import com.nikshet.ab.experiment.exception.BusinessRuleViolationException
import com.nikshet.ab.experiment.repository.ExperimentRepository
import com.nikshet.ab.experiment.repository.ExperimentVariantRepository
import com.nikshet.ab.experiment.repository.ExperimentVersionMetricResultRepository
import com.nikshet.ab.experiment.repository.ExperimentVersionRepository
import com.nikshet.ab.feature.repository.FeatureRepository
import com.nikshet.ab.notification.dto.message.EventContext
import com.nikshet.ab.notification.service.ExperimentEventType
import com.nikshet.ab.notification.service.NotificationEventPublisher
import com.nikshet.ab.proto.MetricServiceProto
import com.nikshet.ab.rollout.service.RolloutService
import com.nikshet.ab.user.service.UserService
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.*
import kotlin.jvm.optionals.getOrNull

@Service
class ExperimentService(
    private val experimentRepository: ExperimentRepository,
    private val experimentVersionRepository: ExperimentVersionRepository,
    private val experimentVariantRepository: ExperimentVariantRepository,
    private val experimentVersionMetricResultRepository: ExperimentVersionMetricResultRepository,
    private val featureRepository: FeatureRepository,
    private val variantValidationService: VariantValidationService,
    private val dslClient: DslCompilationService,
    private val dslMetricCalculationService: DslMetricCalculationService,
    private val metricMetadataService: MetricMetadataService,
    private val experimentConflictService: ExperimentConflictService,
    private val reviewGroupService: ReviewGroupService,
    private val jdbcTemplate: JdbcTemplate,
    private val notificationEventPublisher: NotificationEventPublisher,
    private val userService: UserService,
    private val rolloutService: RolloutService
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun getAllExperiments(
        featureKey: String?,
        ownerId: UUID?,
        status: ExperimentStatus?,
        tagName: String?,
        pageable: org.springframework.data.domain.Pageable,
    ): org.springframework.data.domain.Page<Experiment> {
        logger.trace("Listing experiments with filters")
        val page = experimentRepository.findAllWithFilters(featureKey, ownerId, status?.name, tagName, pageable)
        logger.trace("Experiments listed")
        return page.map { it.toDomain() }
    }

    @Transactional(readOnly = true)
    fun getExperimentById(id: UUID): Experiment {
        logger.trace("Getting experiment by id")
        val entity =
            experimentRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Experiment with id '$id' not found") }

        val feature = featureRepository.findByIdWithTags(entity.featureId)
        val tags = feature?.tags?.map { it.tagName }?.toSet() ?: emptySet()

        logger.trace("Experiment retrieved")
        return entity.toDomain().copy(tags = tags)
    }

    @Transactional(readOnly = true)
    fun getExperimentVersions(experimentId: UUID): List<ExperimentVersion> {
        logger.trace("Fetching versions for experiment")
        val versions =
            experimentVersionRepository
                .findByExperimentIdOrderByVersionNumberDesc(experimentId)
                .map { it.toDomain() }
        logger.trace("Versions fetched")
        return versions
    }

    @Transactional(readOnly = true)
    fun getCurrentVersion(experimentId: UUID): ExperimentVersion {
        logger.trace("Getting current version for experiment")
        val experiment =
            experimentRepository
                .findById(experimentId)
                .orElseThrow { EntityNotFoundException("Experiment with id '$experimentId' not found") }

        val currentVersionId =
            experiment.currentVersionId
                ?: throw BusinessRuleViolationException("Experiment has no current version")

        val version =
            experimentVersionRepository
                .findByIdWithVariants(currentVersionId)
                .orElseThrow { EntityNotFoundException("Current version not found") }

        logger.trace("Current version retrieved")
        return version.toDomain()
    }

    @Transactional(readOnly = true)
    fun getExperimentVersionMetricResults(versionId: UUID): List<ExperimentMetricResult> {
        logger.trace("Fetching metric results for version")
        val results =
            experimentVersionMetricResultRepository
                .findAllByExperimentVersionId(versionId)
                .map { it.toDomain() }
        logger.trace("Metric results fetched")
        return results
    }

    @Transactional
    fun createExperiment(
        featureKey: String,
        name: String,
        ownerId: UUID,
        audiencePercentage: Int,
        variants: List<Variant>,
        targetingDslRaw: String?,
        guardrailDslRaw: String?,
        guardrailCheckFrequencySec: Int?,
        guardrailWindowSec: Int?,
        metricIds: List<UUID>,
        durationSeconds: Long,
    ): Experiment {
        logger.info("Creating experiment: feature='{}', name='{}', owner={}", featureKey, name, ownerId)

        validateFeatureExists(featureKey)
        metricMetadataService.validateMetricIds(metricIds)
        variantValidationService.validateVariants(variants)

        val targetingCompiled = compileDslOrFail(targetingDslRaw, "Targeting")
        val guardrailCompiled = compileDslOrFail(guardrailDslRaw, "Guardrail")

        val savedExperiment = saveExperimentEntity(featureKey, name, ownerId)
        val savedVersion =
            saveInitialVersion(
                experiment = savedExperiment,
                audiencePercentage = audiencePercentage,
                targetingDslRaw = targetingDslRaw,
                targetingCompiled = targetingCompiled,
                guardrailDslRaw = guardrailDslRaw,
                guardrailCompiled = guardrailCompiled,
                guardrailCheckFrequencySec = guardrailCheckFrequencySec,
                guardrailWindowSec = guardrailWindowSec,
                metricIds = metricIds,
                durationSeconds = durationSeconds,
            )
        saveVariants(variants, savedVersion)

        val feature = featureRepository.findByIdWithTags(savedExperiment.featureId)
        val tags = feature?.tags?.map { it.tagName }?.toSet() ?: emptySet()
        val domainExperiment = savedExperiment.toDomain().copy(tags = tags)

        try {
            notificationEventPublisher.publishExperimentEvent(
                eventType = ExperimentEventType.EXPERIMENT_CREATED,
                experimentVersion = savedVersion.toDomain().toResponse(),
                context = buildEventContext(domainExperiment, savedVersion),
            )
        } catch (e: Exception) {
            logger.error("Failed to send notification for experiment creation: {}", e.message)
        }

        logger.info("Experiment created: id={}, feature='{}'", savedExperiment.id, featureKey)
        return domainExperiment
    }

    @Transactional
    fun updateExperiment(
        experimentId: UUID,
        versionNumber: Int,
        audiencePercentage: Int?,
        variants: List<Variant>?,
        targetingDslRaw: String?,
        guardrailDslRaw: String?,
        guardrailCheckFrequencySec: Int?,
        guardrailWindowSec: Int?,
        metricIds: List<UUID>?,
        ownerId: UUID,
        durationSeconds: Long,
    ): ExperimentVersion {
        logger.info("Updating experiment: id={}, version={}", experimentId, versionNumber)

        val currentVersion = getVersionOrFail(experimentId, versionNumber)
        validateDraftStatus(currentVersion)
        validateOwner(currentVersion.experiment, ownerId)

        val newVersionNumber = versionNumber + 1
        val newVariants = variants ?: currentVersion.variants.map { it.toDomain() }
        val newMetricIds = metricIds ?: currentVersion.metricIds.toList()

        variantValidationService.validateVariants(newVariants)
        if (metricIds != null) metricMetadataService.validateMetricIds(newMetricIds)

        val effectiveTargetingDsl = targetingDslRaw ?: currentVersion.targetingDslRaw
        val effectiveGuardrailDsl = guardrailDslRaw ?: currentVersion.guardrailDslRaw

        val targetingCompiled = compileDslOrFail(effectiveTargetingDsl, "Targeting")
        val guardrailCompiled = compileDslOrFail(effectiveGuardrailDsl, "Guardrail")

        val newVersion =
            prepareNewVersion(
                currentVersion = currentVersion,
                newVersionNumber = newVersionNumber,
                audiencePercentage = audiencePercentage ?: currentVersion.audiencePercentage,
                variants = newVariants,
                targetingDslRaw = effectiveTargetingDsl,
                targetingCompiled = targetingCompiled,
                guardrailDslRaw = effectiveGuardrailDsl,
                guardrailCompiled = guardrailCompiled,
                guardrailCheckFrequencySec = guardrailCheckFrequencySec ?: currentVersion.guardrailCheckFrequencySec,
                guardrailWindowSec = guardrailWindowSec ?: currentVersion.guardrailWindowSec,
                metricIds = newMetricIds,
                durationSeconds = durationSeconds,
            )

        saveVariants(newVariants, newVersion)
        updateCurrentVersionReference(currentVersion.experiment, newVersion)

        logger.info("Experiment updated: id={}, newVersion={}", experimentId, newVersionNumber)

        return newVersion.toDomain()
    }

    @Transactional
    fun deleteExperiment(
        experimentId: UUID,
        ownerId: UUID,
    ) {
        logger.info("Deleting experiment: id={}", experimentId)

        val experiment = getExperimentOrFail(experimentId)
        validateOwner(experiment, ownerId)

        experiment.currentVersionId?.let { versionId ->
            val currentVersion = experimentVersionRepository.findById(versionId).orElse(null)
            if (currentVersion != null) {
                validateInactiveStatusForDeletion(currentVersion.status)
                archiveVersion(currentVersion)
            }
        }

        experimentRepository.delete(experiment)
        logger.info("Experiment deleted: id={}", experimentId)
    }

    @Transactional
    fun submitForReview(
        experimentId: UUID,
        versionNumber: Int,
        ownerId: UUID,
    ): ExperimentVersion {
        logger.info("Submitting experiment for review: id={}, version={}", experimentId, versionNumber)

        val version = getVersionInDraftOrFail(experimentId, versionNumber)
        val reviewConfig = validateAndGetReviewConfig(ownerId, experimentId)

        version.status = ExperimentStatus.IN_REVIEW.name
        version.submittedForReviewAt = ZonedDateTime.now()
        version.reviewGroup =
            com.nikshet.ab.experiment.entity
                .ReviewGroupEntity(id = reviewConfig.groupId)
        version.quorumSizeAtSubmission = reviewConfig.quorumSize

        val savedVersion = experimentVersionRepository.save(version)

        try {
            val experiment = getExperimentOrFail(experimentId)
            notificationEventPublisher.publishExperimentEvent(
                eventType = ExperimentEventType.EXPERIMENT_SENT_FOR_REVIEW,
                experimentVersion = savedVersion.toDomain().toResponse(),
                context = buildEventContext(experiment.toDomain(), savedVersion),
            )
        } catch (e: Exception) {
            logger.error("Failed to send notification for review submission: {}", e.message)
        }

        logger.info("Experiment submitted for review: id={}, group={}", experimentId, reviewConfig.groupId)
        return savedVersion.toDomain()
    }

    @Transactional
    fun startExperiment(
        experimentId: UUID,
        requestedBy: UUID,
    ): ExperimentVersion {
        logger.info("Starting experiment: id={}, user={}", experimentId, requestedBy)

        val experiment = getExperimentOrFail(experimentId)
        val currentVersion = getVersionWithVariantsOrFail(experiment.currentVersionId!!)

        validateStatus(currentVersion, ExperimentStatus.APPROVED, "start")
        validateOwnerOrAdmin(experiment, requestedBy)
        acquireLaunchLock()
        checkConflicts(experimentId, experiment.featureId)

        currentVersion.status = ExperimentStatus.RUNNING.name
        currentVersion.startedAt = ZonedDateTime.now()

        val savedVersion = experimentVersionRepository.save(currentVersion)

        try {
            notificationEventPublisher.publishExperimentEvent(
                eventType = ExperimentEventType.EXPERIMENT_STARTED,
                experimentVersion = savedVersion.toDomain().toResponse(),
                context = buildEventContext(experiment.toDomain(), savedVersion),
            )
        } catch (e: Exception) {
            logger.error("Failed to send notification for experiment start: {}", e.message)
        }

        logger.info("Experiment started: id={}, feature='{}'", experimentId, experiment.featureKey)
        return savedVersion.toDomain()
    }

    @Transactional
    fun pauseExperiment(
        experimentId: UUID,
        requestedBy: UUID,
    ): ExperimentVersion {
        logger.info("Pausing experiment: id={}, user={}", experimentId, requestedBy)

        val experiment = getExperimentOrFail(experimentId)
        val currentVersion = getVersionOrFail(experiment.currentVersionId!!)

        validateStatus(currentVersion, ExperimentStatus.RUNNING, "pause")

        currentVersion.status = ExperimentStatus.PAUSED.name
        currentVersion.pausedAt = ZonedDateTime.now()

        val savedVersion = experimentVersionRepository.save(currentVersion)

        try {
            notificationEventPublisher.publishExperimentEvent(
                eventType = ExperimentEventType.EXPERIMENT_PAUSED,
                experimentVersion = savedVersion.toDomain().toResponse(),
                context = buildEventContext(experiment.toDomain(), savedVersion),
            )
        } catch (e: Exception) {
            logger.error("Failed to send notification for experiment pause: {}", e.message)
        }

        logger.info("Experiment paused: id={}", experimentId)
        return savedVersion.toDomain()
    }

    @Transactional
    fun resumeExperiment(
        experimentId: UUID,
        requestedBy: UUID,
    ): ExperimentVersion {
        logger.info("Resuming experiment: id={}, user={}", experimentId, requestedBy)

        val experiment = getExperimentOrFail(experimentId)
        val currentVersion = getVersionOrFail(experiment.currentVersionId!!)

        validateStatus(currentVersion, ExperimentStatus.PAUSED, "resume")
        checkConflicts(experimentId, experiment.featureId)

        currentVersion.status = ExperimentStatus.RUNNING.name
        currentVersion.pausedAt = null

        val savedVersion = experimentVersionRepository.save(currentVersion)

        try {
            notificationEventPublisher.publishExperimentEvent(
                eventType = ExperimentEventType.EXPERIMENT_RESUMED,
                experimentVersion = savedVersion.toDomain().toResponse(),
                context = buildEventContext(experiment.toDomain(), savedVersion),
            )
        } catch (e: Exception) {
            logger.error("Failed to send notification for experiment resume: {}", e.message)
        }

        logger.info("Experiment resumed: id={}", experimentId)
        return savedVersion.toDomain()
    }

    @Transactional
    fun completeExperiment(
        experimentId: UUID,
        requestedBy: UUID,
        comment: String? = null,
        isGuardRailComplete: Boolean = false,
    ): ExperimentVersion {
        logger.info("Completing experiment: id={}, user={}", experimentId, requestedBy)

        val experiment = getExperimentOrFail(experimentId)
        val currentVersion = getVersionWithVariantsOrFail(experiment.currentVersionId!!)

        validateStatusAnyOf(
            currentVersion,
            listOf(ExperimentStatus.RUNNING, ExperimentStatus.PAUSED),
            "complete",
        )

        val endTime = ZonedDateTime.now()
        val startTime =
            currentVersion.startedAt
                ?: throw BusinessRuleViolationException("Experiment has no start time")

        val metricResults = calculateAndSaveMetrics(experimentId, currentVersion, startTime, endTime)

        currentVersion.status = ExperimentStatus.COMPLETED.name
        currentVersion.completedAt = endTime
        currentVersion.metricsCalculatedAt = endTime
        currentVersion.completionComment = comment

        val savedVersion = experimentVersionRepository.save(currentVersion)

        try {
            if (!isGuardRailComplete) {
                notificationEventPublisher.publishExperimentEvent(
                    eventType = ExperimentEventType.EXPERIMENT_COMPLETED,
                    experimentVersion = savedVersion.toDomain().toResponse(),
                    context = buildEventContext(experiment.toDomain(), savedVersion),
                )
            } else {
                notificationEventPublisher.publishGuardrailEvent(
                    experimentVersion = savedVersion.toDomain().toResponse(),
                    context = buildEventContext(experiment.toDomain(), savedVersion),
                )
            }
        } catch (e: Exception) {
            logger.error("Failed to send notification for experiment completion: {}", e.message)
        }

        logger.info(
            "Experiment completed: id={}, version={}, metricsCount={}",
            experimentId,
            savedVersion.versionNumber,
            metricResults.size,
        )

        return savedVersion.toDomain().copy(metricResults = metricResults)
    }

    @Transactional
    fun archiveExperiment(
        experimentId: UUID,
        requestedBy: UUID,
        decision: ExperimentCompletionDecision,
        winnerVariantId: UUID?,
        comment: String,
        endTime: Instant?,
        smartRollout: Boolean
    ): ExperimentVersion {
        logger.info("Archiving experiment: id={}, decision={}", experimentId, decision)

        val experiment = getExperimentOrFail(experimentId)
        val currentVersion = getVersionWithVariantsOrFail(experiment.currentVersionId!!)

        validateStatus(currentVersion, ExperimentStatus.COMPLETED, "archive")
        require(comment.isNotBlank()) { "Completion comment is required" }

        if (decision == ExperimentCompletionDecision.ROLLOUT) {
            requireNotNull(winnerVariantId) { "winnerVariantId is required for ROLLOUT decision" }
            val winnerVariant =
                currentVersion.variants.find { it.id == winnerVariantId }
                    ?: throw EntityNotFoundException("Winner variant $winnerVariantId not found")

            val defaultValues = featureRepository.findById(experiment.featureId).get().defaultValue

            updateFeatureFlagDefaultValue(
                experiment.featureId,
                experiment.featureKey,
                winnerVariant.value,
                experimentId,
                requestedBy,
            )
            currentVersion.featureFlagUpdatedAt = ZonedDateTime.now()

            if (smartRollout) {
                rolloutService.createRolloutConfig(
                    experimentId,
                    winnerVariantId,
                    true,
                    endTime,
                    defaultValues
                )
            }
        }

        currentVersion.status = ExperimentStatus.ARCHIVED.name
        currentVersion.archivedAt = ZonedDateTime.now()
        currentVersion.completionDecision = decision.name
        currentVersion.winnerVariantId = winnerVariantId
        currentVersion.completionComment = comment

        val savedVersion = experimentVersionRepository.save(currentVersion)

        try {
            notificationEventPublisher.publishExperimentEvent(
                eventType = ExperimentEventType.EXPERIMENT_ARCHIVED,
                experimentVersion = savedVersion.toDomain().toResponse(),
                context = buildEventContext(experiment.toDomain(), savedVersion),
            )
        } catch (e: Exception) {
            logger.error("Failed to send notification for experiment archive: {}", e.message)
        }

        logger.info(
            "Experiment archived: id={}, version={}, decision={}",
            experimentId,
            savedVersion.versionNumber,
            decision,
        )

        return savedVersion.toDomain()
    }

    @Transactional(readOnly = true)
    fun getExperimentVersionMetricsTimeSeries(
        experimentId: UUID,
        versionNumber: Int,
        request: ExperimentMetricsTimeSeriesRequest,
    ): ExperimentMetricsTimeSeriesResponse {
        logger.trace("Calculating time series metrics for experiment version")

        val version = validateVersionOwnership(experimentId, versionNumber)
        val metricIds = version.metricIds

        if (metricIds.isEmpty()) {
            logger.trace("No metrics to calculate")
            return ExperimentMetricsTimeSeriesResponse(
                experimentId = experimentId,
                versionId = versionNumber,
                timeRange = TimeRangeDto(request.startTime, request.endTime),
                metrics = emptyList(),
            )
        }

        val variants = prepareVariantsWithDefault(version)
        val results = calculateTimeSeriesForMetrics(metricIds, experimentId, variants, request)

        logger.trace("Time series calculated")
        return ExperimentMetricsTimeSeriesResponse(
            experimentId = experimentId,
            versionId = versionNumber,
            timeRange = TimeRangeDto(request.startTime, request.endTime),
            metrics = results,
        )
    }

    private fun buildEventContext(
        experiment: Experiment,
        version: ExperimentVersionEntity,
    ): EventContext {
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

    private fun validateFeatureExists(featureKey: String) {
        featureRepository.findByFeatureKeyWithTags(featureKey)
            ?: throw EntityNotFoundException("Feature with key '$featureKey' not found")
    }

    private fun compileDslOrFail(
        dslRaw: String?,
        type: String,
    ): String? {
        val result = if (type == "Targeting") dslClient.compileTargeting(dslRaw) else dslClient.compileGuardrail(dslRaw)
        if (!result.success) {
            throw BusinessRuleViolationException("$type DSL compilation failed: ${result.errors.joinToString("; ")}")
        }
        return result.compiledBase64
    }

    private fun validateAndGetReviewConfig(
        ownerId: UUID,
        experimentId: UUID,
    ): ReviewConfig {
        val groups = reviewGroupService.getGroupsForExperimenter(ownerId)
        if (groups.isEmpty()) {
            logger.warn("Experimenter has no review groups: userId={}", ownerId)
            throw BusinessRuleViolationException("Experimenter must be assigned to at least one review group")
        }
        return reviewGroupService.getReviewConfig(ownerId)
    }

    private fun acquireLaunchLock() {
        val lockAcquired =
            jdbcTemplate.queryForObject(
                "SELECT pg_try_advisory_xact_lock(hashtext('experiment_launch'))",
                Boolean::class.java,
            ) ?: false

        if (!lockAcquired) {
            logger.warn("Failed to acquire launch lock")
            throw BusinessRuleViolationException("Another experiment launch in progress")
        }
    }

    private fun checkConflicts(
        experimentId: UUID,
        featureId: UUID,
    ) {
        val conflictResult = experimentConflictService.checkConflict(experimentId, featureId)
        if (conflictResult.hasConflict) {
            logger.warn("Conflict detected for experiment {}", experimentId)
            throw BusinessRuleViolationException(
                "Cannot proceed: active experiment exists on same feature or shared tags: ${conflictResult.conflictingExperimentIds}",
            )
        }
    }

    private fun saveExperimentEntity(
        featureKey: String,
        name: String,
        ownerId: UUID,
    ): ExperimentEntity {
        val feature = featureRepository.findByFeatureKeyWithTags(featureKey)!!
        val entity = ExperimentEntity(featureKey = featureKey, featureId = feature.id!!, name = name, ownerId = ownerId)
        return experimentRepository.save(entity)
    }

    private fun saveInitialVersion(
        experiment: ExperimentEntity,
        audiencePercentage: Int,
        targetingDslRaw: String?,
        targetingCompiled: String?,
        guardrailDslRaw: String?,
        guardrailCompiled: String?,
        guardrailCheckFrequencySec: Int?,
        guardrailWindowSec: Int?,
        metricIds: List<UUID>,
        durationSeconds: Long,
    ): ExperimentVersionEntity {
        val version =
            ExperimentVersionEntity(
                experiment = experiment,
                versionNumber = 1,
                status = ExperimentStatus.DRAFT.name,
                audiencePercentage = audiencePercentage,
                targetingDslRaw = targetingDslRaw,
                targetingDslCompiled = targetingCompiled,
                guardrailDslRaw = guardrailDslRaw,
                guardrailDslCompiled = guardrailCompiled,
                guardrailCheckFrequencySec = guardrailCheckFrequencySec,
                guardrailWindowSec = guardrailWindowSec,
                metricIds = metricIds,
                durationSeconds = durationSeconds,
            )
        val saved = experimentVersionRepository.save(version)
        experiment.currentVersionId = saved.id
        experimentRepository.save(experiment)
        return saved
    }

    private fun saveVariants(
        variants: List<Variant>,
        version: ExperimentVersionEntity,
    ) {
        variants.forEach { variant ->
            experimentVariantRepository.save(ExperimentVariantEntity.fromDomain(variant, version))
        }
    }

    private fun prepareNewVersion(
        currentVersion: ExperimentVersionEntity,
        newVersionNumber: Int,
        audiencePercentage: Int,
        variants: List<Variant>,
        targetingDslRaw: String?,
        targetingCompiled: String?,
        guardrailDslRaw: String?,
        guardrailCompiled: String?,
        guardrailCheckFrequencySec: Int?,
        guardrailWindowSec: Int?,
        metricIds: List<UUID>,
        durationSeconds: Long,
    ): ExperimentVersionEntity {
        val newVersion =
            ExperimentVersionEntity(
                experiment = currentVersion.experiment,
                versionNumber = newVersionNumber,
                status = ExperimentStatus.DRAFT.name,
                audiencePercentage = audiencePercentage,
                targetingDslRaw = targetingDslRaw,
                targetingDslCompiled = targetingCompiled,
                guardrailDslRaw = guardrailDslRaw,
                guardrailDslCompiled = guardrailCompiled,
                guardrailCheckFrequencySec = guardrailCheckFrequencySec,
                guardrailWindowSec = guardrailWindowSec,
                metricIds = metricIds,
                durationSeconds = durationSeconds,
            )
        val saved = experimentVersionRepository.save(newVersion)
        updateCurrentVersionReference(currentVersion.experiment, saved)
        return saved
    }

    private fun updateCurrentVersionReference(
        experiment: ExperimentEntity,
        version: ExperimentVersionEntity,
    ) {
        experiment.currentVersionId = version.id
        experimentRepository.save(experiment)
    }

    private fun archiveVersion(version: ExperimentVersionEntity) {
        version.status = ExperimentStatus.ARCHIVED.name
        version.archivedAt = ZonedDateTime.now()
        experimentVersionRepository.save(version)
    }

    private fun calculateAndSaveMetrics(
        experimentId: UUID,
        version: ExperimentVersionEntity,
        startTime: ZonedDateTime,
        endTime: ZonedDateTime,
    ): List<ExperimentMetricResult> {
        val feature =
            featureRepository.findById(version.experiment.featureId).getOrNull()
                ?: throw EntityNotFoundException("Feature not found")

        val variants =
            version.variants.map { it.toDomain() } +
                listOf(
                    Variant(
                        UUID.fromString("00000000-0000-0000-0000-000000000000"),
                        "DEFAULT",
                        feature.defaultValue,
                        0,
                    ),
                )

        val results =
            dslMetricCalculationService.calculateExperimentMetrics(
                experimentId = experimentId,
                experimentVersionId = version.id!!,
                metricIds = version.metricIds,
                variants = variants,
                experimentStartTime = startTime,
                experimentEndTime = endTime,
            )

        if (results.isNotEmpty()) {
            val entities =
                results.map {
                    ExperimentVersionMetricResultEntity.fromDomain(it, version)
                }
            experimentVersionMetricResultRepository.saveAll(entities)
        }
        return results
    }

    private fun updateFeatureFlagDefaultValue(
        featureId: UUID,
        featureKey: String,
        newValue: String,
        experimentId: UUID,
        updatedBy: UUID,
    ) {
        logger.info("Updating feature flag default: key='{}', new='{}', updated by={}", featureKey, newValue, updatedBy)
        try {
            val feature =
                featureRepository.findById(featureId).getOrNull()
                    ?: throw EntityNotFoundException("Feature flag with id '$featureId' not found")

            val oldValue = feature.defaultValue
            feature.defaultValue = newValue
            featureRepository.save(feature)

            logger.info("Feature flag updated: key='{}', old='{}', new='{}'", featureKey, oldValue, newValue)
        } catch (e: Exception) {
            logger.error("Failed to update feature flag for experiment {}", experimentId, e)
            throw BusinessRuleViolationException("Failed to update feature flag: ${e.message}")
        }
    }

    private fun prepareVariantsWithDefault(version: ExperimentVersionEntity): List<Variant> {
        val feature =
            featureRepository.findById(version.experiment.featureId).getOrNull()
                ?: throw EntityNotFoundException("Feature not found")

        return version.variants.map { it.toDomain() } +
            listOf(
                Variant(
                    UUID.fromString("00000000-0000-0000-0000-000000000000"),
                    "DEFAULT",
                    feature.defaultValue,
                    0,
                ),
            )
    }

    private fun calculateTimeSeriesForMetrics(
        metricIds: List<UUID>,
        experimentId: UUID,
        variants: List<Variant>,
        request: ExperimentMetricsTimeSeriesRequest,
    ): List<MetricTimeSeriesDto> {
        val results = mutableListOf<MetricTimeSeriesDto>()
        val variantIds = variants.map { it.id.toString() }

        for (metricId in metricIds) {
            try {
                val compiledMetric =
                    metricMetadataService.getCompiledMetric(metricId)
                        ?: throw IllegalStateException("Compiled metric not found for metricId=$metricId")

                val metricName = metricMetadataService.getMetricName(metricId) ?: "Unknown"

                val plotResponse =
                    dslClient.calculateMetricPlot(
                        compiledMetricBase64 = compiledMetric,
                        experimentId = experimentId,
                        variantIds = variantIds,
                        startTime = request.startTime,
                        endTime = request.endTime,
                        bucketUnit = request.bucketUnit,
                        bucketValue = request.bucketValue,
                    )

                val variantResults = buildVariantTimeSeries(plotResponse, variants)
                results.add(
                    MetricTimeSeriesDto(
                        metricId = metricId,
                        metricName = metricName,
                        variantResults = variantResults,
                    ),
                )
            } catch (e: Exception) {
                logger.error("Failed to calculate time series for metric {} experiment {}", metricId, experimentId, e)
            }
        }
        return results
    }

    private fun buildVariantTimeSeries(
        response: MetricServiceProto.CalculatePlotResponse,
        variants: List<Variant>,
    ): List<VariantTimeSeriesDto> {
        val variantResults = mutableListOf<VariantTimeSeriesDto>()

        if (response.status == MetricServiceProto.MetricOperationStatus.SUCCESS) {
            for (variantPlot in response.variantPlotsList) {
                val variant = variants.find { it.id == UUID.fromString(variantPlot.variantId) }
                if (variant != null) {
                    val points =
                        variantPlot.pointsList.map { point ->
                            PlotPointDto(
                                timestamp =
                                    Instant
                                        .ofEpochMilli(point.timestampUnixMs * 1000)
                                        .atZone(ZoneId.systemDefault()),
                                value = point.value,
                                sampleSize = point.sampleSize,
                            )
                        }
                    variantResults.add(
                        VariantTimeSeriesDto(
                            variantId = variant.id!!,
                            variantName = variant.name,
                            points = points,
                        ),
                    )
                }
            }
        } else {
            logger.warn("Plot calculation failed: status={}", response.status)
            for (variant in variants) {
                variantResults.add(
                    VariantTimeSeriesDto(
                        variantId = variant.id!!,
                        variantName = variant.name,
                        points = emptyList(),
                    ),
                )
            }
        }
        return variantResults
    }

    private fun getExperimentOrFail(id: UUID): ExperimentEntity =
        experimentRepository.findById(id).orElseThrow { EntityNotFoundException("Experiment with id '$id' not found") }

    private fun getVersionOrFail(
        experimentId: UUID,
        versionNumber: Int,
    ): ExperimentVersionEntity =
        experimentVersionRepository.findByExperimentIdAndVersionNumber(experimentId, versionNumber)
            ?: throw EntityNotFoundException("Version $versionNumber not found for experiment $experimentId")

    private fun getVersionOrFail(versionId: UUID): ExperimentVersionEntity =
        experimentVersionRepository.findById(versionId).orElseThrow { EntityNotFoundException("Version not found") }

    private fun getVersionWithVariantsOrFail(versionId: UUID): ExperimentVersionEntity =
        experimentVersionRepository
            .findByIdWithVariants(versionId)
            .orElseThrow { EntityNotFoundException("Version not found") }

    private fun getVersionInDraftOrFail(
        experimentId: UUID,
        versionNumber: Int,
    ): ExperimentVersionEntity =
        experimentVersionRepository.findByExperimentIdAndVersionNumberAndStatus(
            experimentId,
            versionNumber,
            ExperimentStatus.DRAFT.name,
        ) ?: throw EntityNotFoundException("Version $versionNumber not found or not in DRAFT status")

    private fun validateDraftStatus(version: ExperimentVersionEntity) {
        if (version.status != ExperimentStatus.DRAFT.name) {
            throw BusinessRuleViolationException("Can only update DRAFT versions, current status: ${version.status}")
        }
    }

    private fun validateOwner(
        experiment: ExperimentEntity,
        requesterId: UUID,
    ) {
        if (experiment.ownerId != requesterId) {
            throw BusinessRuleViolationException("Only owner can perform this action")
        }
    }

    private fun validateOwnerOrAdmin(
        experiment: ExperimentEntity,
        requesterId: UUID,
    ) {
        if (experiment.ownerId != requesterId) {
            logger.warn("Non-owner attempting action: ownerId={} requestedBy={}", experiment.ownerId, requesterId)
            throw BusinessRuleViolationException("Only owner or Admin can perform this action")
        }
    }

    private fun validateInactiveStatusForDeletion(status: String) {
        if (status in listOf(ExperimentStatus.RUNNING.name, ExperimentStatus.PAUSED.name)) {
            throw BusinessRuleViolationException("Cannot delete active experiment, complete it first")
        }
    }

    private fun validateStatus(
        version: ExperimentVersionEntity,
        expected: ExperimentStatus,
        action: String,
    ) {
        if (version.status != expected.name) {
            throw BusinessRuleViolationException("Can only $action ${expected.name} experiments, current status: ${version.status}")
        }
    }

    private fun validateStatusAnyOf(
        version: ExperimentVersionEntity,
        expected: List<ExperimentStatus>,
        action: String,
    ) {
        if (version.status !in expected.map { it.name }) {
            throw BusinessRuleViolationException(
                "Can only $action experiments with status ${expected.map { it.name }}, current: ${version.status}",
            )
        }
    }

    private fun validateVersionOwnership(
        experimentId: UUID,
        versionNumber: Int,
    ): ExperimentVersionEntity {
        val version =
            experimentVersionRepository.findByExperimentIdAndVersionNumber(experimentId, versionNumber)
                ?: throw EntityNotFoundException("Experiment version $versionNumber or $experimentId not found")

        if (version.experiment.id != experimentId) {
            throw BusinessRuleViolationException("Version $versionNumber does not belong to experiment $experimentId")
        }
        return version
    }
}
