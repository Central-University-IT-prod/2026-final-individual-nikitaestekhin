package com.nikshet.ab.user.repository

import com.nikshet.ab.user.entity.UserRoleEntity
import com.nikshet.ab.user.entity.UserRoleKey
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface UserRoleRepository : JpaRepository<UserRoleEntity, UserRoleKey> {
    fun findRolesByUserId(
        @Param("userId") userId: UUID,
    ): Set<UserRoleEntity>

    fun deleteAllByUserId(userId: UUID)
}
