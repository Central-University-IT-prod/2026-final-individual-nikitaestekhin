package com.nikshet.ab.user.testdata

import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.dto.request.UserBulkCreateRequest
import com.nikshet.ab.user.dto.request.UserCreateRequest
import com.nikshet.ab.user.dto.request.UserRoleUpdateRequest
import com.nikshet.ab.user.dto.request.UserUpdateRequest
import com.nikshet.ab.user.dto.response.UserResponse
import com.nikshet.ab.user.entity.UserEntity
import com.nikshet.ab.user.entity.UserRole
import java.util.*

object TestDataFactory {
    fun adminUser(id: UUID = UUID.randomUUID()): UserData =
        UserData(
            id,
            "admin",
            "admin@test.com",
            listOf(UserRole.ADMIN),
        )

    fun approverUser(id: UUID = UUID.randomUUID()): UserData =
        UserData(
            id,
            "approver",
            "approver@test.com",
            listOf(UserRole.APPROVER),
        )

    fun viewerUser(id: UUID = UUID.randomUUID()): UserData =
        UserData(
            id,
            "viewer",
            "viewer@test.com",
            listOf(UserRole.VIEWER),
        )

    fun validUserCreateRequest(
        username: String = "newuser",
        email: String = "new@test.com",
        password: String = "SecurePass123",
        roles: Set<UserRole> = setOf(UserRole.VIEWER),
    ): UserCreateRequest =
        UserCreateRequest(
            username = username,
            email = email,
            password = password,
            roles = roles,
        )

    fun validUserUpdateRequest(
        username: String? = "updateduser",
        email: String? = "updated@test.com",
        password: String? = "NewSecurePass456",
        isActive: Boolean? = true,
        roles: Set<UserRole>? = null,
    ): UserUpdateRequest =
        UserUpdateRequest(
            username = username,
            email = email,
            password = password,
            isActive = isActive,
            roles = roles,
        )

    fun validUserRoleUpdateRequest(
        roles: Set<UserRole> =
            setOf(
                UserRole.EXPERIMENTER,
                UserRole.VIEWER,
            ),
    ): UserRoleUpdateRequest = UserRoleUpdateRequest(roles = roles)

    fun validUserBulkCreateRequest(vararg users: UserCreateRequest): UserBulkCreateRequest =
        UserBulkCreateRequest(
            users =
                if (users.isEmpty()) {
                    listOf(
                        validUserCreateRequest("user1", "u1@test.com", "pass1"),
                        validUserCreateRequest("user2", "u2@test.com", "pass2"),
                        validUserCreateRequest("user3", "u3@test.com", "pass3"),
                    )
                } else {
                    users.toList()
                },
        )

    fun userEntity(
        id: UUID = UUID.randomUUID(),
        username: String = "testuser",
        email: String = "test@test.com",
        password: String = "\$2a\$10\$hashedpassword",
        isActive: Boolean = true,
    ): UserEntity =
        UserEntity(
            id = id,
            username = username,
            email = email,
            password = password,
            isActive = isActive,
            roles = mutableSetOf(),
        )

    fun expectedUserResponse(
        id: UUID = UUID.randomUUID(),
        username: String = "testuser",
        email: String = "test@test.com",
        isActive: Boolean = true,
        roles: Set<UserRole> = setOf(UserRole.VIEWER),
    ): UserResponse =
        UserResponse(
            id = id,
            username = username,
            email = email,
            isActive = isActive,
            roles = roles,
        )
}
