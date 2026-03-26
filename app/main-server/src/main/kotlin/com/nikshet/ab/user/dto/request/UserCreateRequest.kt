package com.nikshet.ab.user.dto.request

import com.nikshet.ab.user.entity.UserRole
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size

data class UserCreateRequest(
    @field:NotBlank(message = "Username is required")
    @field:Size(min = 3, max = 100, message = "Username must be 3-100 characters")
    val username: String,
    @field:NotBlank(message = "Email is required")
    @field:Email(message = "Invalid email format")
    @field:Size(max = 255, message = "Email must be less than 255 characters")
    val email: String,
    @field:NotBlank(message = "Password is required")
    @field:Size(min = 8, max = 255, message = "Password must be 8-255 characters")
    val password: String,
    @field:NotEmpty(message = "At least one role is required")
    val roles: Set<UserRole> = setOf(UserRole.VIEWER),
)
