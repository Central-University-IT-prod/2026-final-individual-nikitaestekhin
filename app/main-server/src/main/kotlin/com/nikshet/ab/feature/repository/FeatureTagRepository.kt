package com.nikshet.ab.feature.repository

import com.nikshet.ab.feature.entity.FeatureTagEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface FeatureTagRepository : JpaRepository<FeatureTagEntity, UUID> {
    fun findByTagName(tagName: String): FeatureTagEntity?

    fun existsByTagName(tagName: String): Boolean

    fun findAllByTagNameIn(values: List<String>): List<FeatureTagEntity>

    fun findByTagNameIn(values: Collection<String>): List<FeatureTagEntity>
}
