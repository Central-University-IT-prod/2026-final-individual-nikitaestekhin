package com.nikshet.ab.user.dto.request

import com.nikshet.ab.user.entity.UserRole
import jakarta.validation.constraints.NotEmpty

data class UserRoleUpdateRequest(
    @field:NotEmpty(message = "Roles list cannot be empty")
    val roles: Set<UserRole>,
)
