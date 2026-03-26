package com.nikshet.ab.auth.repository

import com.nikshet.ab.auth.entity.RefreshTokenSessionEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface RefreshTokenSessionRepository : JpaRepository<RefreshTokenSessionEntity, UUID> {
    fun save(session: RefreshTokenSessionEntity)
}
