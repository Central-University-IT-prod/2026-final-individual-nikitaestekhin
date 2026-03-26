package com.nikshet.ab.user.dto.request

import com.nikshet.ab.user.entity.UserRole
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.Size

data class UserUpdateRequest(
    @field:Size(min = 3, max = 100, message = "Username must be 3-100 characters")
    val username: String? = null,
    @field:Email(message = "Invalid email format")
    @field:Size(max = 255, message = "Email must be less than 255 characters")
    val email: String? = null,
    @field:Size(min = 8, message = "Password must be at least 8 characters")
    val password: String? = null,
    val isActive: Boolean? = null,
    val roles: Set<UserRole>? = null,
)
