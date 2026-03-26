package com.nikshet.ab.metrics.repository

import com.nikshet.ab.metrics.entity.MetricEntity
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface MetricRepository : JpaRepository<MetricEntity, UUID> {
    fun findByMetricKey(metricKey: String): MetricEntity?

    fun existsByMetricKey(metricKey: String): Boolean

    @Query(
        """
        SELECT m FROM MetricEntity m
        WHERE (:metricKey IS NULL OR m.metricKey LIKE %:metricKey%)
          AND (:isActive IS NULL OR m.isActive = :isActive)
        """,
    )
    fun findAllWithFilters(
        @Param("metricKey") metricKey: String?,
        @Param("isActive") isActive: Boolean?,
        pageable: Pageable,
    ): Page<MetricEntity>
}
