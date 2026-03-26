package com.nikshet.ab.notification.entity

import com.nikshet.ab.notification.domain.NotificationChannelDomain
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.ZonedDateTime
import java.util.*

@Entity
@Table(
    name = "notification_channels",
    indexes = [
        Index(name = "idx_channels_type", columnList = "type"),
        Index(name = "idx_channels_active", columnList = "is_active"),
    ],
)
data class NotificationChannelEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @Column(name = "type", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    var type: NotificationChannelDomain.ChannelType,
    @Column(name = "address", nullable = false, length = 255)
    var address: String,
    @Column(name = "name", length = 255)
    var name: String? = null,
    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
)
