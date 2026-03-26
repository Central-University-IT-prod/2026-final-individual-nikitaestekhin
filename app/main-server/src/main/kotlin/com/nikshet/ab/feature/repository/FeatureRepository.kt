package com.nikshet.ab.feature.repository

import com.nikshet.ab.feature.entity.FeatureEntity
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface FeatureRepository : JpaRepository<FeatureEntity, UUID> {
    fun findByFeatureKey(featureKey: String): FeatureEntity?

    fun existsByFeatureKey(featureKey: String): Boolean

    @Query(
        """
        SELECT DISTINCT f FROM FeatureEntity f
        LEFT JOIN f.tags t
        WHERE (:featureKey IS NULL OR f.featureKey LIKE %:featureKey%)
          AND (:featureType IS NULL OR f.featureType = :featureType)
          AND (:isActive IS NULL OR f.isActive = :isActive)
          AND (:tagName IS NULL OR t.tagName = :tagName)
        """,
    )
    fun findAllWithFilters(
        @Param("featureKey") featureKey: String?,
        @Param("featureType") featureType: com.nikshet.ab.feature.domain.FeatureFlagType?,
        @Param("isActive") isActive: Boolean?,
        @Param("tagName") tagName: String?,
        pageable: Pageable,
    ): Page<FeatureEntity>

    @Query("SELECT f FROM FeatureEntity f WHERE f.featureKey IN :featureKeys")
    fun findAllByFeatureKeys(featureKeys: List<String>): List<FeatureEntity>

    @Query(
        """
        SELECT f FROM FeatureEntity f
        LEFT JOIN FETCH f.tags
        WHERE f.id = :id
    """,
    )
    fun findByIdWithTags(
        @Param("id") id: UUID,
    ): FeatureEntity?

    @Query(
        """
        SELECT f FROM FeatureEntity f
        LEFT JOIN FETCH f.tags
        WHERE f.featureKey = :featureKey
    """,
    )
    fun findByFeatureKeyWithTags(
        @Param("featureKey") featureKey: String,
    ): FeatureEntity?
}
