package com.nikshet.ab.user.service

import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.dto.request.UserBulkCreateRequest
import com.nikshet.ab.user.dto.request.UserRoleUpdateRequest
import com.nikshet.ab.user.dto.request.UserUpdateRequest
import com.nikshet.ab.user.entity.UserEntity
import com.nikshet.ab.user.entity.UserRole
import com.nikshet.ab.user.entity.UserRoleEntity
import com.nikshet.ab.user.exception.UserAlreadyExists
import com.nikshet.ab.user.repository.UserRepository
import com.nikshet.ab.user.repository.UserRoleRepository
import com.nikshet.ab.user.testdata.TestDataFactory.userEntity
import com.nikshet.ab.user.testdata.TestDataFactory.validUserBulkCreateRequest
import com.nikshet.ab.user.testdata.TestDataFactory.validUserCreateRequest
import io.mockk.*
import org.junit.jupiter.api.*
import org.springframework.data.repository.findByIdOrNull
import org.springframework.security.crypto.password.PasswordEncoder
import java.util.*

class UserServiceTest {
    private lateinit var userRepository: UserRepository
    private lateinit var userRoleRepository: UserRoleRepository
    private lateinit var passwordEncoder: PasswordEncoder
    private lateinit var userService: UserService

    @BeforeEach
    fun setup() {
        userRepository = mockk(relaxed = true)
        userRoleRepository = mockk(relaxed = true)
        passwordEncoder = mockk(relaxed = true)
        userService = UserService(userRepository, userRoleRepository, passwordEncoder)
    }

    @AfterEach
    fun cleanup() {
        clearAllMocks()
    }

    @Nested
    inner class CreateUserTests {
        @Test
        fun `createUser - encodes password and saves user`() {
            val request = validUserCreateRequest()
            val userId = UUID.randomUUID()
            val hashedPassword = "hashedpassword"

            every { userRepository.existsByUsername(request.username) } returns false
            every { userRepository.existsByEmail(request.email) } returns false
            every { passwordEncoder.encode(request.password) } returns hashedPassword
            every { userRepository.findByIdOrNull(any()) } returns userEntity(userId)

            val userSlot = slot<UserEntity>()
            every { userRepository.save(capture(userSlot)) } answers {
                userSlot.captured.apply { this.id = userId }
            }

            every { userRoleRepository.saveAll(any<List<UserRoleEntity>>()) } returns emptyList()

            val result = userService.createUser(request, UUID.randomUUID())

            verify { passwordEncoder.encode(request.password) }
            verify { userRepository.save(any()) }
            verify { userRoleRepository.saveAll(any<List<UserRoleEntity>>()) }

            assert(result.getId() == userId)
            assert(result.username == request.username)
            assert(result.getEmail() == request.email)
            assert(result.getRoles().toSet() == request.roles)
        }

        @Test
        fun `createUser - throws UserAlreadyExists for duplicate username`() {
            val request = validUserCreateRequest()

            every { userRepository.existsByUsername(request.username) } returns true
            every { userRepository.existsByEmail(request.email) } returns false

            val exception =
                assertThrows<UserAlreadyExists> {
                    userService.createUser(request, UUID.randomUUID())
                }

            assert(exception.message!!.contains("Username '${request.username}' already exists"))
            verify(exactly = 0) { userRepository.save(any()) }
        }

        @Test
        fun `createUser - throws UserAlreadyExists for duplicate email`() {
            val request = validUserCreateRequest()

            every { userRepository.existsByUsername(request.username) } returns false
            every { userRepository.existsByEmail(request.email) } returns true

            val exception =
                assertThrows<UserAlreadyExists> {
                    userService.createUser(request, UUID.randomUUID())
                }

            assert(exception.message!!.contains("Email '${request.email}' already exists"))
            verify(exactly = 0) { userRepository.save(any()) }
        }
    }

    @Nested
    inner class CreateUsersBulkTests {
        @Test
        fun `createUsersBulk - all valid users returns success`() {
            val request = validUserBulkCreateRequest()
            val hashedPassword = "hashedpassword"

            request.users.forEach { userRequest ->
                every { userRepository.existsByUsername(userRequest.username) } returns false
                every { userRepository.existsByEmail(userRequest.email) } returns false
                every { passwordEncoder.encode(userRequest.password) } returns hashedPassword
            }

            every { userRepository.findByIdOrNull(any()) } returns userEntity()

            val usersSlot = slot<List<UserEntity>>()
            every { userRepository.saveAll(capture(usersSlot)) } answers {
                usersSlot.captured.map { user ->
                    user.apply { id = UUID.randomUUID() }
                }
            }

            every { userRoleRepository.saveAll(any<List<UserRoleEntity>>()) } returns emptyList()

            val result = userService.createUsersBulk(request, UUID.randomUUID())

            assert(result.created.size == request.users.size)
            assert(result.failed.isEmpty())
            verify { userRoleRepository.saveAll(ofType<Iterable<UserRoleEntity>>()) }
        }

        @Test
        fun `createUsersBulk - partial success with duplicates`() {
            val validUser1 = validUserCreateRequest("user1", "u1@test.com", "pass1")
            val duplicateUser = validUserCreateRequest("user1", "u2@test.com", "pass2")
            val validUser2 = validUserCreateRequest("user3", "u3@test.com", "pass3")

            val request = UserBulkCreateRequest(users = listOf(validUser1, duplicateUser, validUser2))
            val hashedPassword = "hashedpassword"

            // First user - valid
            every { userRepository.existsByUsername("user1") } returns false
            every { userRepository.existsByEmail("u1@test.com") } returns false
            every { passwordEncoder.encode("pass1") } returns hashedPassword

            // Second user - duplicate (trigger on second check)
            every { userRepository.existsByUsername("user1") } returnsMany listOf(false, true)

            // Third user - valid
            every { userRepository.existsByUsername("user3") } returns false
            every { userRepository.existsByEmail("u3@test.com") } returns false
            every { passwordEncoder.encode("pass3") } returns hashedPassword

            every { userRepository.findByIdOrNull(any()) } returns userEntity()

            val usersSlot = slot<List<UserEntity>>()
            every { userRepository.saveAll(capture(usersSlot)) } answers {
                usersSlot.captured.map { user ->
                    user.apply { id = UUID.randomUUID() }
                }
            }

            every { userRoleRepository.saveAll(any<List<UserRoleEntity>>()) } returns emptyList()

            val result = userService.createUsersBulk(request, UUID.randomUUID())

            println(result)

            assert(result.created.size == 2)
            assert(result.failed.size == 1)
            assert(result.failed[0].username == "user1")
            assert(result.failed[0].errors.any { it.contains("already exists") })
        }
    }

    @Nested
    inner class UpdateUserTests {
        @Test
        fun `updateUser - updates username and email`() {
            val userId = UUID.randomUUID()
            val currentUser = userEntity(id = userId, username = "olduser", email = "old@test.com")
            val request =
                UserUpdateRequest(
                    username = "newusername",
                    email = "new@test.com",
                )

            every { userRepository.findById(userId) } returns Optional.of(currentUser)
            every { userRepository.existsByUsername("newusername") } returns false
            every { userRepository.existsByEmail("new@test.com") } returns false

            val userSlot = slot<UserEntity>()
            every { userRepository.save(capture(userSlot)) } answers {
                userSlot.captured
            }

            val result = userService.updateUser(userId, request, userId)

            assert(result.username == "newusername")
            assert(result.getEmail() == "new@test.com")
            verify { userRepository.save(any()) }
        }

        @Test
        fun `updateUser - updates password and encodes it`() {
            val userId = UUID.randomUUID()
            val currentUser = userEntity(id = userId)
            val request = UserUpdateRequest(password = "newpassword")
            val hashedPassword = "newhashedpassword"

            every { userRepository.findById(userId) } returns Optional.of(currentUser)
            every { passwordEncoder.encode("newpassword") } returns hashedPassword

            val userSlot = slot<UserEntity>()
            every { userRepository.save(capture(userSlot)) } answers {
                userSlot.captured.apply {
                    this.password = hashedPassword
                }
            }

            userService.updateUser(userId, request, userId)

            verify { passwordEncoder.encode("newpassword") }
            verify { userRepository.save(any()) }
        }
    }

    @Nested
    inner class UpdateRolesTests {
        @Test
        fun `updateRoles - deletes old roles and assigns new ones`() {
            val userId = UUID.randomUUID()
            val request = UserRoleUpdateRequest(roles = setOf(UserRole.EXPERIMENTER, UserRole.VIEWER))
            val currentUser = userEntity(id = userId)

            every { userService.getUserById(userId) } answers {
                UserData(userId, "test", "test@test.com", emptyList())
            }
            every { userRepository.findById(userId) } returns Optional.of(currentUser)
            every { userRepository.findById(any()) } returns Optional.of(currentUser)
            every { userRoleRepository.deleteAllByUserId(userId) } returns Unit

            val rolesSlot = slot<List<UserRoleEntity>>()
            every { userRoleRepository.saveAll(capture(rolesSlot)) } answers {
                rolesSlot.captured
            }

            val result = userService.updateRoles(userId, request, UUID.randomUUID())

            verify { userRoleRepository.deleteAllByUserId(userId) }
            verify { userRoleRepository.saveAll(any<List<UserRoleEntity>>()) }
            assert(result.getId() == userId)
        }
    }

    @Nested
    inner class DeactivateUserTests {
        @Test
        fun `deactivateUser - sets isActive to false`() {
            val userId = UUID.randomUUID()
            val user = userEntity(id = userId, isActive = true)

            every { userRepository.findById(userId) } returns Optional.of(user)

            val userSlot = slot<UserEntity>()
            every { userRepository.save(capture(userSlot)) } answers {
                userSlot.captured.apply { this.isActive = false }
            }

            userService.deactivateUser(userId)

            verify { userRepository.save(any()) }
            assert(!userSlot.captured.isActive)
        }
    }
}
