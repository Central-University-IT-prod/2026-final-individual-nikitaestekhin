package com.nikshet.ab.user.dto.request

import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size

data class UserBulkCreateRequest(
    @field:NotEmpty(message = "Users list cannot be empty")
    @field:Size(max = 100, message = "Maximum 100 users per bulk request")
    val users: List<UserCreateRequest>,
)
