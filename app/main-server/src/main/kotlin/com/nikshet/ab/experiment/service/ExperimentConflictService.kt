package com.nikshet.ab.experiment.service

import com.nikshet.ab.experiment.entity.ExperimentEntity
import com.nikshet.ab.experiment.repository.ExperimentRepository
import com.nikshet.ab.feature.repository.FeatureRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.*

@Service
class ExperimentConflictService(
    private val experimentRepository: ExperimentRepository,
    private val featureRepository: FeatureRepository,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun checkConflict(
        experimentId: UUID?,
        featureId: UUID,
    ): ConflictCheckResult {
        logger.trace("Checking conflicts for feature")
        val excludeId = experimentId ?: UUID.fromString("00000000-0000-0000-0000-000000000000")

        val conflictingExperiments = findConflictingExperimentsWithTags(featureId, excludeId)

        return buildResult(conflictingExperiments, featureId)
    }

    private fun findConflictingExperimentsWithTags(
        featureId: UUID,
        excludeId: UUID,
    ): List<ExperimentEntity> {
        val feature = featureRepository.findByIdWithTags(featureId)

        if (feature == null) {
            logger.warn("Feature not found, skipping conflict check")
            return emptyList()
        }

        return experimentRepository.findActiveByFeatureIdOrSharedTagWithLock(
            featureId = featureId,
            excludeExperimentId = excludeId,
        )
    }

    private fun buildResult(
        conflicts: List<ExperimentEntity>,
        featureId: UUID,
    ): ConflictCheckResult {
        if (conflicts.isEmpty()) {
            logger.trace("No conflicts detected")
            return ConflictCheckResult(hasConflict = false, conflictingExperimentIds = emptyList())
        }

        logger.warn("Conflict detected: {} active experiments found, target feature_id: {}", conflicts.size, featureId)

        return ConflictCheckResult(
            hasConflict = true,
            conflictingExperimentIds = conflicts.mapNotNull { it.id },
        )
    }
}

data class ConflictCheckResult(
    val hasConflict: Boolean,
    val conflictingExperimentIds: List<UUID>,
)
