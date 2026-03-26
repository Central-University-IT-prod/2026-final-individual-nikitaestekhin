package com.nikshet.ab.user.controller

import com.nikshet.ab.auth.component.UserArgumentResolver
import com.nikshet.ab.auth.component.UserIdArgumentResolver
import com.nikshet.ab.auth.config.TestSecurityConfig
import com.nikshet.ab.security.component.JwtAuthenticationFilter
import com.nikshet.ab.testutil.TestExtensions.objectMapper
import com.nikshet.ab.testutil.clearAuth
import com.nikshet.ab.testutil.withAuth
import com.nikshet.ab.user.contoller.UserController
import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.dto.request.UserCreateRequest
import com.nikshet.ab.user.dto.request.UserUpdateRequest
import com.nikshet.ab.user.dto.response.UserBulkCreateResponse
import com.nikshet.ab.user.entity.UserRole
import com.nikshet.ab.user.exception.UserAlreadyExists
import com.nikshet.ab.user.service.UserService
import com.nikshet.ab.user.testdata.TestDataFactory.adminUser
import com.nikshet.ab.user.testdata.TestDataFactory.approverUser
import com.nikshet.ab.user.testdata.TestDataFactory.expectedUserResponse
import com.nikshet.ab.user.testdata.TestDataFactory.validUserBulkCreateRequest
import com.nikshet.ab.user.testdata.TestDataFactory.validUserCreateRequest
import com.nikshet.ab.user.testdata.TestDataFactory.validUserRoleUpdateRequest
import com.nikshet.ab.user.testdata.TestDataFactory.validUserUpdateRequest
import com.nikshet.ab.user.testdata.TestDataFactory.viewerUser
import io.mockk.*
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.FilterType
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.*

@TestConfiguration
class ProfileTestConfig {
    @Bean
    fun getUserService(): UserService = mockk(relaxed = true)
}

@WebMvcTest(
    controllers = [UserController::class],
    excludeFilters = [
        ComponentScan.Filter(
            type = FilterType.ASSIGNABLE_TYPE,
            classes = [
                JwtAuthenticationFilter::class,
            ],
        ),
    ],
)
@Import(TestSecurityConfig::class, UserArgumentResolver::class, UserIdArgumentResolver::class, ProfileTestConfig::class)
class UserControllerWebMvcTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var userService: UserService

    private val admin = adminUser()
    private val viewer = viewerUser()

    @BeforeEach
    fun setup() {
        println(userService)
        clearAuth()
    }

    @AfterEach
    fun cleanup() {
        clearAllMocks()
    }

    @Nested
    inner class CreateUserTests {
        @Test
        fun `createUser - valid request returns 201`() {
            val request = validUserCreateRequest()
            val expectedResponse =
                expectedUserResponse(
                    id = UUID.randomUUID(),
                    username = request.username,
                    email = request.email,
                    roles = request.roles,
                )

            every { userService.createUser(any<UserCreateRequest>(), any<UUID>()) } returns
                UserData(
                    expectedResponse.id,
                    expectedResponse.username,
                    expectedResponse.email,
                    expectedResponse.roles.toList(),
                )

            withAuth(admin) {
                mockMvc
                    .perform(
                        post("/api/v1/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isCreated)
                    .andExpect(jsonPath("$.id").exists())
                    .andExpect(jsonPath("$.username").value(request.username))
                    .andExpect(jsonPath("$.email").value(request.email))
                    .andExpect(jsonPath("$.roles").isArray)
            }

            verify { userService.createUser(any(), any()) }
        }

        @Test
        fun `createUser - duplicate username returns 409`() {
            val request = validUserCreateRequest()

            every { userService.createUser(any(), any()) } throws
                UserAlreadyExists("Username '${request.username}' already exists")

            withAuth(admin) {
                mockMvc
                    .perform(
                        post("/api/v1/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isConflict)
            }
        }

        @Test
        fun `createUser - duplicate email returns 409`() {
            val request = validUserCreateRequest()
            every { userService.createUser(any(), any()) } throws
                UserAlreadyExists("Email '${request.email}' already exists")

            withAuth(admin) {
                mockMvc
                    .perform(
                        post("/api/v1/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isConflict)
            }
        }

        @Test
        fun `createUser - non-admin returns 403`() {
            val request = validUserCreateRequest()

            withAuth(viewer) {
                mockMvc
                    .perform(
                        post("/api/v1/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isForbidden)
            }

            verify(exactly = 0) { userService.createUser(any(), any()) }
        }

        @Test
        fun `createUser - invalid email format returns 400`() {
            val invalidRequest =
                UserCreateRequest(
                    username = "testuser",
                    email = "invalid-email", // invalid format
                    password = "SecurePass123",
                    roles = setOf(UserRole.VIEWER),
                )

            withAuth(admin) {
                mockMvc
                    .perform(
                        post("/api/v1/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(invalidRequest)),
                    ).andExpect(status().isBadRequest)
            }
        }

        @Test
        fun `createUser - password too short returns 400`() {
            val invalidRequest =
                UserCreateRequest(
                    username = "testuser",
                    email = "test@test.com",
                    password = "short", // < 8 chars
                    roles = setOf(UserRole.VIEWER),
                )

            withAuth(admin) {
                mockMvc
                    .perform(
                        post("/api/v1/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(invalidRequest)),
                    ).andExpect(status().isBadRequest)
            }
        }
    }

    @Nested
    inner class CreateUsersBulkTests {
        @Test
        fun `createUsersBulk - valid request returns 201`() {
            val request = validUserBulkCreateRequest()
            val createdResponses =
                request.users.mapIndexed { _, userRequest ->
                    expectedUserResponse(
                        id = UUID.randomUUID(),
                        username = userRequest.username,
                        email = userRequest.email,
                        roles = userRequest.roles,
                    )
                }
            val expectedResponse =
                UserBulkCreateResponse(
                    created = createdResponses,
                    failed = emptyList(),
                )

            every { userService.createUsersBulk(any(), any()) } returns expectedResponse

            withAuth(admin) {
                mockMvc
                    .perform(
                        post("/api/v1/users/bulk")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isCreated)
                    .andExpect(jsonPath("$.created").isArray)
                    .andExpect(jsonPath("$.created.length()").value(createdResponses.size))
                    .andExpect(jsonPath("$.failed").isArray)
                    .andExpect(jsonPath("$.failed.length()").value(0))
            }

            verify { userService.createUsersBulk(any(), any()) }
        }

        @Test
        fun `createUsersBulk - non-admin returns 403`() {
            val request = validUserBulkCreateRequest()

            withAuth(viewer) {
                mockMvc
                    .perform(
                        post("/api/v1/users/bulk")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isForbidden)
            }

            verify(exactly = 0) { userService.createUsersBulk(any(), any()) }
        }
    }

    @Nested
    inner class GetCurrentUserTests {
        @Test
        fun `getCurrentUser - returns 200 with user data`() {
            val expectedResponse =
                expectedUserResponse(
                    id = viewer.getId(),
                    username = viewer.username,
                    email = viewer.getEmail(),
                    roles = viewer.getRoles().toSet(),
                )

            every { userService.getCurrentUser(viewer.getId()) } returns
                UserData(
                    expectedResponse.id,
                    expectedResponse.username,
                    expectedResponse.email,
                    expectedResponse.roles.toList(),
                )

            withAuth(viewer) {
                mockMvc
                    .perform(get("/api/v1/users/me"))
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$.id").value(viewer.getId().toString()))
                    .andExpect(jsonPath("$.username").value(viewer.username))
                    .andExpect(jsonPath("$.email").value(viewer.getEmail()))
            }

            verify { userService.getCurrentUser(viewer.getId()) }
        }
    }

    @Nested
    inner class GetUserByIdTests {
        @Test
        fun `getUserById - admin can get any user`() {
            val userId = UUID.randomUUID()
            val expectedResponse = expectedUserResponse(id = userId)

            every { userService.getUserById(userId) } returns
                UserData(
                    expectedResponse.id,
                    expectedResponse.username,
                    expectedResponse.email,
                    expectedResponse.roles.toList(),
                )

            withAuth(admin) {
                mockMvc
                    .perform(get("/api/v1/users/$userId"))
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$.id").value(userId.toString()))
            }

            verify { userService.getUserById(userId) }
        }

        @Test
        fun `getUserById - user can get themselves`() {
            val userId = viewer.getId()
            val expectedResponse = expectedUserResponse(id = userId)

            every { userService.getUserById(userId) } returns
                UserData(
                    expectedResponse.id,
                    expectedResponse.username,
                    expectedResponse.email,
                    expectedResponse.roles.toList(),
                )

            withAuth(viewer) {
                mockMvc
                    .perform(get("/api/v1/users/$userId"))
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$.id").value(userId.toString()))
            }

            verify { userService.getUserById(userId) }
        }

        @Test
        fun `getUserById - user cannot get another user`() {
            val otherUserId = UUID.randomUUID()

            withAuth(viewer) {
                mockMvc
                    .perform(get("/api/v1/users/$otherUserId"))
                    .andExpect(status().isForbidden)
            }

            verify(exactly = 0) { userService.getUserById(otherUserId) }
        }
    }

    @Nested
    inner class UpdateUserTests {
        @Test
        fun `updateUser - admin can update any user`() {
            val userId = UUID.randomUUID()
            val request = validUserUpdateRequest()
            val expectedResponse =
                expectedUserResponse(
                    id = userId,
                    username = request.username!!,
                    email = request.email!!,
                )

            every { userService.updateUser(userId, any(), any()) } returns
                UserData(
                    expectedResponse.id,
                    expectedResponse.username,
                    expectedResponse.email,
                    expectedResponse.roles.toList(),
                )

            withAuth(admin) {
                mockMvc
                    .perform(
                        put("/api/v1/users/$userId")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isOk)
                    .andExpect(jsonPath("$.username").value(request.username))
                    .andExpect(jsonPath("$.email").value(request.email))
            }

            verify { userService.updateUser(userId, any(), any()) }
        }

        @Test
        fun `updateUser - user can update themselves`() {
            val userId = viewer.getId()
            val request = validUserUpdateRequest(username = "newname")

            every { userService.updateUser(userId, any(), userId) } returns
                UserData(
                    userId,
                    request.username!!,
                    viewer.getEmail(),
                    viewer.getRoles(),
                )

            withAuth(viewer) {
                mockMvc
                    .perform(
                        put("/api/v1/users/$userId")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isOk)
                    .andExpect(jsonPath("$.username").value(request.username))
            }

            verify { userService.updateUser(userId, any(), userId) }
        }

        @Test
        fun `updateUser - non-admin cannot update roles`() {
            val userId = viewer.getId()
            val request = UserUpdateRequest(roles = setOf(UserRole.ADMIN))

            withAuth(viewer) {
                mockMvc
                    .perform(
                        put("/api/v1/users/$userId")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isForbidden)
            }
        }

        @Test
        fun `updateUser - user cannot deactivate themselves`() {
            val userId = viewer.getId()
            val request = UserUpdateRequest(isActive = false)

            withAuth(viewer) {
                mockMvc
                    .perform(
                        put("/api/v1/users/$userId")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isForbidden)
            }
        }
    }

    @Nested
    inner class DeactivateUserTests {
        @Test
        fun `deactivateUser - admin can deactivate other user`() {
            val userId = UUID.randomUUID()

            every { userService.deactivateUser(userId) } just Runs

            withAuth(admin) {
                mockMvc
                    .perform(delete("/api/v1/users/$userId"))
                    .andExpect(status().isNoContent)
            }

            verify { userService.deactivateUser(userId) }
        }

        @Test
        fun `deactivateUser - cannot deactivate self`() {
            val userId = admin.getId()

            withAuth(admin) {
                mockMvc
                    .perform(delete("/api/v1/users/$userId"))
                    .andExpect(status().isForbidden)
            }

            verify(exactly = 0) { userService.deactivateUser(userId) }
        }

        @Test
        fun `deactivateUser - non-admin returns 403`() {
            val userId = UUID.randomUUID()

            withAuth(viewer) {
                mockMvc
                    .perform(delete("/api/v1/users/$userId"))
                    .andExpect(status().isForbidden)
            }

            verify(exactly = 0) { userService.deactivateUser(userId) }
        }
    }

    @Nested
    inner class GetUserRolesTests {
        @Test
        fun `getUserRoles - admin can get any user roles`() {
            val userId = UUID.randomUUID()
            val expectedRoles = setOf(UserRole.VIEWER, UserRole.EXPERIMENTER)

            every { userService.getUserRoles(userId) } returns expectedRoles

            withAuth(admin) {
                mockMvc
                    .perform(get("/api/v1/users/$userId/roles"))
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$").isArray)
                    .andExpect(jsonPath("$.length()").value(expectedRoles.size))
            }

            verify { userService.getUserRoles(userId) }
        }

        @Test
        fun `getUserRoles - user can get their own roles`() {
            val userId = viewer.getId()
            val expectedRoles = setOf(UserRole.VIEWER)

            every { userService.getUserRoles(userId) } returns expectedRoles

            withAuth(viewer) {
                mockMvc
                    .perform(get("/api/v1/users/$userId/roles"))
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$").isArray)
            }

            verify { userService.getUserRoles(userId) }
        }

        @Test
        fun `getUserRoles - approver can get other user roles`() {
            val userId = UUID.randomUUID()
            val approver = approverUser()
            val expectedRoles = setOf(UserRole.VIEWER)

            every { userService.getUserRoles(userId) } returns expectedRoles

            withAuth(approver) {
                mockMvc
                    .perform(get("/api/v1/users/$userId/roles"))
                    .andExpect(status().isOk)
            }

            verify { userService.getUserRoles(userId) }
        }
    }

    @Nested
    inner class UpdateUserRolesTests {
        @Test
        fun `updateUserRoles - admin can update roles`() {
            val userId = UUID.randomUUID()
            val request = validUserRoleUpdateRequest()
            val expectedRoles = request.roles

            every { userService.updateRoles(userId, any(), any()) } returns
                UserData(userId, "test", "test@test.com", emptyList())
            every { userService.getUserRoles(userId) } returns expectedRoles

            withAuth(admin) {
                mockMvc
                    .perform(
                        put("/api/v1/users/$userId/roles")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isOk)
                    .andExpect(jsonPath("$").isArray)
                    .andExpect(jsonPath("$.length()").value(expectedRoles.size))
            }

            verify { userService.updateRoles(userId, any(), any()) }
            verify { userService.getUserRoles(userId) }
        }

        @Test
        fun `updateUserRoles - non-admin returns 403`() {
            val userId = UUID.randomUUID()
            val request = validUserRoleUpdateRequest()

            withAuth(viewer) {
                mockMvc
                    .perform(
                        put("/api/v1/users/$userId/roles")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)),
                    ).andExpect(status().isForbidden)
            }

            verify(exactly = 0) { userService.updateRoles(any(), any(), any()) }
        }
    }
}
