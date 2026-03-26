package com.nikshet.ab.experiment.repository

import com.nikshet.ab.experiment.entity.ExperimenterGroupEntity
import com.nikshet.ab.experiment.entity.ExperimenterGroupKey
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface ExperimenterGroupRepository : JpaRepository<ExperimenterGroupEntity, ExperimenterGroupKey> {
    fun findByIdExperimenterId(experimenterId: UUID): List<ExperimenterGroupEntity>

    @Modifying
    @Query(
        """
        DELETE FROM ExperimenterGroupEntity e WHERE e.id.experimenterId = :experimenterId AND e.id.groupId = :groupId
        """,
    )
    fun deleteByExperimenterIdAndGroupId(
        @Param("experimenterId") experimenterId: UUID,
        @Param("groupId") groupId: UUID,
    )
}
