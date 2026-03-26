package com.nikshet.ab.notification.entity

import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import java.io.Serializable
import java.time.ZonedDateTime
import java.util.*

@Embeddable
data class NotificationRuleChannelKey(
    @Column(name = "rule_id", nullable = false)
    val ruleId: UUID,
    @Column(name = "channel_id", nullable = false)
    val channelId: UUID,
) : Serializable

@Entity
@Table(
    name = "notification_rule_channels",
    indexes = [
        Index(name = "idx_rule_channels_rule", columnList = "rule_id"),
        Index(name = "idx_rule_channels_channel", columnList = "channel_id"),
    ],
)
data class NotificationRuleChannelEntity(
    @EmbeddedId
    val id: NotificationRuleChannelKey,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "rule_id",
        referencedColumnName = "id",
        insertable = false,
        updatable = false,
    )
    val rule: NotificationRuleEntity,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "channel_id",
        referencedColumnName = "id",
        insertable = false,
        updatable = false,
    )
    val channel: NotificationChannelEntity,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: ZonedDateTime = ZonedDateTime.now(),
)
