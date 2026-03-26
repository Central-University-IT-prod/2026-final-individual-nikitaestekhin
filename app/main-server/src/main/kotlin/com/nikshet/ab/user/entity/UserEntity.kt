package com.nikshet.ab.user.entity

import jakarta.persistence.*
import java.time.ZonedDateTime
import java.util.*

@Entity
@Table(name = "users")
data class UserEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @Column(name = "username", nullable = false, unique = true, length = 100)
    var username: String,
    @Column(name = "email", nullable = false, unique = true, length = 255)
    var email: String,
    @Column(name = "password", nullable = false, length = 255)
    var password: String,
    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
    @OneToMany(
        targetEntity = UserRoleEntity::class,
        mappedBy = "user",
        cascade = [CascadeType.REMOVE],
    )
    var roles: MutableSet<UserRoleEntity>,
)
