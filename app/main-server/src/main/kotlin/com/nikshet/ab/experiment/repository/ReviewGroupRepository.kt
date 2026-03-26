package com.nikshet.ab.experiment.repository

import com.nikshet.ab.experiment.entity.ReviewGroupEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface ReviewGroupRepository : JpaRepository<ReviewGroupEntity, UUID> {
    fun existsByName(name: String): Boolean

    fun findByName(name: String): ReviewGroupEntity?
}
