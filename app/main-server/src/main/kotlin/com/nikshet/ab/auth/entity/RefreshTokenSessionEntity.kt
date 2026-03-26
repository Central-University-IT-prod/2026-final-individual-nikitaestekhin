package com.nikshet.ab.auth.entity

import jakarta.persistence.*
import org.springframework.data.annotation.CreatedDate
import java.time.Instant
import java.util.*

@Entity
@Table(
    name = "refresh_token_sessions",
    indexes = [
        Index(name = "idx_refresh_user_id", columnList = "user_id"),
        Index(name = "idx_refresh_expires_at", columnList = "expires_at"),
    ],
)
data class RefreshTokenSessionEntity(
    @Id
    val id: UUID,
    @Column(name = "user_id", nullable = false, updatable = false)
    val userId: UUID,
    @Column(name = "expires_at", nullable = false, updatable = false)
    val expiresAt: Instant,
    @Column(name = "created_at", nullable = false, updatable = false)
    @CreatedDate
    val createdAt: Instant = Instant.now(),
)
