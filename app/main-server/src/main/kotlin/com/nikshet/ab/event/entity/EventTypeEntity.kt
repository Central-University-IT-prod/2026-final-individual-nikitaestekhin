package com.nikshet.ab.event.entity

import com.nikshet.ab.event.domain.EventTypeDomain
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.annotations.UpdateTimestamp
import org.hibernate.type.SqlTypes
import java.time.ZonedDateTime
import java.util.*

@Entity
@Table(
    name = "event_types",
    indexes = [
        Index(name = "idx_event_key", columnList = "event_key"),
        Index(name = "idx_active", columnList = "is_active"),
    ],
)
data class EventTypeEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @Column(name = "event_key", nullable = false, unique = true, length = 255)
    var eventKey: String,
    @Column(name = "name", nullable = false, length = 255)
    var name: String,
    @Column(name = "description", length = 2000)
    var description: String? = null,
    @Column(name = "validation_schema", nullable = false, columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    var validationSchema: Map<String, Any>,
    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
) {
    fun toDomain(): EventTypeDomain =
        EventTypeDomain(
            id = requireNotNull(id) { "EventType ID cannot be null" },
            eventKey = eventKey,
            name = name,
            description = description,
            validationSchema = validationSchema,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    companion object {
        fun fromDomain(domain: EventTypeDomain): EventTypeEntity =
            EventTypeEntity(
                id = domain.id,
                eventKey = domain.eventKey,
                name = domain.name,
                description = domain.description,
                validationSchema = domain.validationSchema,
                isActive = domain.isActive,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt,
            )
    }
}
