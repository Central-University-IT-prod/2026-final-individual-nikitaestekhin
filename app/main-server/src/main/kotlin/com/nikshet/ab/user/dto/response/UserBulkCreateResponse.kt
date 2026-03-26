package com.nikshet.ab.user.dto.response

data class UserBulkCreateResponse(
    val created: List<UserResponse>,
    val failed: List<BulkCreateFailure>,
)

data class BulkCreateFailure(
    val index: Int,
    val username: String?,
    val email: String?,
    val errors: List<String>,
)
