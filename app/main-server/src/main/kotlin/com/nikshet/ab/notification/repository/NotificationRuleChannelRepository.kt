package com.nikshet.ab.notification.repository

import com.nikshet.ab.notification.entity.NotificationRuleChannelEntity
import com.nikshet.ab.notification.entity.NotificationRuleChannelKey
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface NotificationRuleChannelRepository : JpaRepository<NotificationRuleChannelEntity, NotificationRuleChannelKey> {
    @Query("SELECT rc FROM NotificationRuleChannelEntity rc WHERE rc.id.ruleId = :ruleId")
    fun findAllByRuleId(
        @Param("ruleId") ruleId: UUID,
    ): List<NotificationRuleChannelEntity>

    @Modifying
    @Query("DELETE FROM NotificationRuleChannelEntity rc WHERE rc.id.ruleId = :ruleId")
    fun deleteAllByRuleId(
        @Param("ruleId") ruleId: UUID,
    )
}
