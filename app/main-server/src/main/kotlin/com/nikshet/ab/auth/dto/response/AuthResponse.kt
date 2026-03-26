package com.nikshet.ab.auth.dto.response

import com.nikshet.ab.user.entity.UserRole
import java.util.UUID

data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresIn: Long,
    val refreshTokenExpiresIn: Long,
    val user: UserInfo,
) {
    data class UserInfo(
        val id: UUID,
        val username: String,
        val email: String,
        val roles: Set<UserRole>,
    )
}
