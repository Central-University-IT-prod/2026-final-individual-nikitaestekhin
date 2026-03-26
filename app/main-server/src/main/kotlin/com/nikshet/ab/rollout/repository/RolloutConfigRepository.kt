package com.nikshet.ab.rollout.repository

import com.nikshet.ab.rollout.entity.RolloutConfigEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface RolloutConfigRepository : JpaRepository<RolloutConfigEntity, UUID> {
    fun findByExperimentId(experimentId: UUID): RolloutConfigEntity?
    fun existsByExperimentId(experimentId: UUID): Boolean
    fun findByExperimentIdAndEnabled(experimentId: UUID, enabled: Boolean): RolloutConfigEntity?
}
