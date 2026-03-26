package com.nikshet.ab.user.repository

import com.nikshet.ab.user.entity.UserEntity
import com.nikshet.ab.user.entity.UserRole
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface UserRepository : JpaRepository<UserEntity, UUID> {
    @EntityGraph(attributePaths = ["roles"])
    fun findByEmail(email: String): UserEntity?

    fun existsByUsername(username: String): Boolean

    fun existsByEmail(email: String): Boolean

    @Query(
        """
    SELECT DISTINCT u FROM UserEntity u
    LEFT JOIN u.roles ur
    WHERE (:username IS NULL OR u.username LIKE %:username%)
      AND (:email IS NULL OR u.email LIKE %:email%)
      AND (:isActive IS NULL OR u.isActive = :isActive)
      AND (:role IS NULL OR ur.id.role = :role)
    """,
    )
    fun findAllWithFilters(
        @Param("username") username: String?,
        @Param("email") email: String?,
        @Param("isActive") isActive: Boolean?,
        @Param("role") role: UserRole?,
        pageable: Pageable,
    ): Page<UserEntity>
}
