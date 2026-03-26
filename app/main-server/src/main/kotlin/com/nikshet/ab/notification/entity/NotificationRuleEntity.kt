package com.nikshet.ab.notification.entity

import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.ZonedDateTime
import java.util.*

@Entity
@Table(
    name = "notification_rules",
    indexes = [
        Index(name = "idx_rules_event_type", columnList = "event_type"),
        Index(name = "idx_rules_severity", columnList = "severity"),
        Index(name = "idx_rules_feature", columnList = "feature_id"),
        Index(name = "idx_rules_review_group", columnList = "review_group_id"),
        Index(name = "idx_rules_active", columnList = "is_active"),
    ],
)
data class NotificationRuleEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @Column(name = "name", nullable = false, length = 255)
    var name: String,
    @Column(name = "event_type", length = 100)
    var eventType: String? = null,
    @Column(name = "severity", length = 50)
    @Enumerated(EnumType.STRING)
    var severity: Severity? = null,
    @Column(name = "feature_id", columnDefinition = "uuid")
    var featureId: UUID? = null,
    @Column(name = "review_group_id", columnDefinition = "uuid")
    var reviewGroupId: UUID? = null,
    @Column(name = "message_template", columnDefinition = "TEXT")
    var messageTemplate: String? = null,
    @Column(name = "rate_limit")
    var rateLimit: Int? = null,
    @Column(name = "rate_limit_window_sec", nullable = false)
    var rateLimitWindowSec: Int = 3600,
    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
) {
    enum class Severity {
        INFO,
        WARNING,
        CRITICAL,
    }
}
