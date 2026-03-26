package com.nikshet.ab.user.dto.response

import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.entity.UserRole
import java.util.UUID

data class UserResponse(
    val id: UUID,
    val username: String,
    val email: String,
    val isActive: Boolean,
    val roles: Set<UserRole>,
) {
    companion object {
        fun fromDomain(data: UserData): UserResponse =
            UserResponse(
                id = data.getId(),
                username = data.username,
                email = data.getEmail(),
                isActive = true,
                roles = data.getRoles().toSet(),
            )
    }
}
