package com.nikshet.ab.experiment.repository

import com.nikshet.ab.experiment.entity.ExperimentVariantEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface ExperimentVariantRepository : JpaRepository<ExperimentVariantEntity, UUID>
