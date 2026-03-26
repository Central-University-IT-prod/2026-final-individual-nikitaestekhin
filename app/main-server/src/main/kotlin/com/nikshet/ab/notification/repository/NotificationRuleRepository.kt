package com.nikshet.ab.notification.repository

import com.nikshet.ab.notification.entity.NotificationRuleEntity
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface NotificationRuleRepository : JpaRepository<NotificationRuleEntity, UUID> {
    @Query(
        """
        SELECT r FROM NotificationRuleEntity r 
        WHERE (:eventType IS NULL OR r.eventType = :eventType)
        AND (:severity IS NULL OR r.severity = :severity)
        AND (:featureId IS NULL OR r.featureId = :featureId)
        AND (:isActive IS NULL OR r.isActive = :isActive)
    """,
    )
    fun findAllWithFilters(
        @Param("eventType") eventType: String?,
        @Param("severity") severity: NotificationRuleEntity.Severity?,
        @Param("featureId") featureId: UUID?,
        @Param("isActive") isActive: Boolean?,
        pageable: Pageable,
    ): Page<NotificationRuleEntity>
}
