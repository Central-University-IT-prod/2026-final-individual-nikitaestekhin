package com.nikshet.ab.rollout.service

import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.rollout.dto.response.RolloutStatusResponse
import com.nikshet.ab.rollout.entity.RolloutConfigEntity
import com.nikshet.ab.rollout.repository.RolloutConfigRepository
import org.springframework.stereotype.Service
import org.springframework.http.HttpStatus
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class RolloutService(
    private val rolloutConfigRepository: RolloutConfigRepository
) {
    @Transactional
    fun createRolloutConfig(
        experimentId: UUID,
        variantId: UUID,
        enabled: Boolean,
        endTime: Instant?,
        defaultValue: String
    ) {
        if (!enabled) {
            return
        }

        requireNotNull(endTime) { "rolloutEndTime must be provided when rolloutEnabled is true" }
        require(endTime.isAfter(Instant.now())) { "rolloutEndTime must be in the future" }

        if (rolloutConfigRepository.existsByExperimentId(experimentId)) {
            throw ServiceException("Rollout config already exists for experiment $experimentId", HttpStatus.BAD_REQUEST)
        }

        val config = RolloutConfigEntity(
            experimentId = experimentId,
            variantId = variantId,
            startTime = Instant.now(),
            endTime = endTime,
            enabled = true,
            defaultValue = defaultValue 
        )

        rolloutConfigRepository.save(config)
    }

    fun getConfigByExperimentId(experimentId: UUID): RolloutConfigEntity? {
        return rolloutConfigRepository.findByExperimentIdAndEnabled(experimentId, true)
    }


    fun getRolloutStatus(experimentId: UUID): RolloutStatusResponse? {
        val config = rolloutConfigRepository.findByExperimentId(experimentId) ?: return null
        
        val now = Instant.now()
        val currentPercentage = calculateCurrentPercentage(config, now)

        return RolloutStatusResponse(
            experimentId = experimentId,
            variantId = config.variantId,
            isEnabled = config.enabled,
            currentPercentage = currentPercentage,
            startTime = config.startTime,
            endTime = config.endTime
        )
    }

    @Transactional
    fun disableRolloutEnabled(experimentId: UUID): RolloutConfigEntity? {
        val config = rolloutConfigRepository.findByExperimentId(experimentId) ?: return null
        config.enabled = false
        return rolloutConfigRepository.save(config)
    }

    private fun calculateCurrentPercentage(config: RolloutConfigEntity, now: Instant): Double {
        return when {
            now.isBefore(config.startTime) -> 0.0
            now.isAfter(config.endTime) -> 100.0
            else -> {
                val totalDuration = config.endTime.epochSecond - config.startTime.epochSecond
                val elapsedTime = now.epochSecond - config.startTime.epochSecond
                if (totalDuration <= 0) 100.0
                else (elapsedTime.toDouble() / totalDuration) * 100.0
            }
        }
    }
}
