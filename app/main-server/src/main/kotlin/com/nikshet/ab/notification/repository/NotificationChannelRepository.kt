package com.nikshet.ab.notification.repository

import com.nikshet.ab.notification.domain.NotificationChannelDomain
import com.nikshet.ab.notification.entity.NotificationChannelEntity
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface NotificationChannelRepository : JpaRepository<NotificationChannelEntity, UUID> {
    @Query(
        """
        SELECT c FROM NotificationChannelEntity c 
        WHERE (:type IS NULL OR c.type = :type)
        AND (:isActive IS NULL OR c.isActive = :isActive)
    """,
    )
    fun findAllWithFilters(
        @Param("type") type: NotificationChannelDomain.ChannelType?,
        @Param("isActive") isActive: Boolean?,
        pageable: Pageable,
    ): Page<NotificationChannelEntity>

    fun existsByAddressAndType(
        address: String,
        type: NotificationChannelDomain.ChannelType,
    ): Boolean
}
