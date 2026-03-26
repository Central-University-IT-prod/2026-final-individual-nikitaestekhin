package com.nikshet.ab.user.entity

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import java.io.Serializable
import java.time.OffsetDateTime
import java.util.UUID

enum class UserRole(
    val displayName: String,
) {
    ADMIN("Admin"),
    EXPERIMENTER("Experimenter"),
    APPROVER("Approver"),
    VIEWER("Viewer"),
    ;

    companion object {
        fun fromString(role: String): UserRole =
            entries.firstOrNull { it.name.equals(role, ignoreCase = true) }
                ?: throw IllegalArgumentException("Invalid role: $role")
    }
}

@Embeddable
data class UserRoleKey(
    @Column(name = "user_id", nullable = false)
    val userId: UUID,
    @Column(name = "role", nullable = false)
    @Enumerated(EnumType.STRING)
    val role: UserRole,
) : Serializable

@Entity
@Table(
    name = "user_roles",
    indexes = [
        Index(name = "idx_user_roles_user_id", columnList = "user_id"),
        Index(name = "idx_user_roles_role", columnList = "role"),
        Index(name = "idx_user_roles_assigned_by", columnList = "assigned_by"),
    ],
)
class UserRoleEntity(
    @EmbeddedId
    val id: UserRoleKey,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", insertable = false, updatable = false)
    val user: UserEntity?,
    @Column(name = "assigned_at", nullable = false, updatable = false)
    @CreationTimestamp
    val assignedAt: OffsetDateTime = OffsetDateTime.now(),
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by", referencedColumnName = "id", nullable = false)
    val assignedBy: UserEntity?,
)
