package com.nikshet.ab.user.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.dto.request.UserBulkCreateRequest
import com.nikshet.ab.user.dto.request.UserCreateRequest
import com.nikshet.ab.user.dto.request.UserRoleUpdateRequest
import com.nikshet.ab.user.dto.request.UserUpdateRequest
import com.nikshet.ab.user.dto.response.BulkCreateFailure
import com.nikshet.ab.user.dto.response.UserBulkCreateResponse
import com.nikshet.ab.user.dto.response.UserResponse
import com.nikshet.ab.user.entity.UserEntity
import com.nikshet.ab.user.entity.UserRole
import com.nikshet.ab.user.entity.UserRoleEntity
import com.nikshet.ab.user.entity.UserRoleKey
import com.nikshet.ab.user.exception.UserAlreadyExists
import com.nikshet.ab.user.repository.UserRepository
import com.nikshet.ab.user.repository.UserRoleRepository
import jakarta.transaction.Transactional
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import java.util.*
import kotlin.jvm.optionals.getOrNull

@Service
class UserService(
    private val userRepository: UserRepository,
    private val userRoleRepository: UserRoleRepository,
    private val passwordEncoder: PasswordEncoder,
) {
    private fun validateUserUnique(
        username: String,
        email: String,
    ) {
        if (userRepository.existsByUsername(username)) {
            throw UserAlreadyExists("Username '$username' already exists")
        }
        if (userRepository.existsByEmail(email)) {
            throw UserAlreadyExists("Email '$email' already exists")
        }
    }

    @Transactional
    @Throws(UserAlreadyExists::class)
    fun createUser(
        request: UserCreateRequest,
        assignedBy: UUID?,
    ): UserData {
        validateUserUnique(request.username, request.email)

        val user =
            UserEntity(
                username = request.username,
                email = request.email,
                password = passwordEncoder.encode(request.password)!!,
                isActive = true,
                roles = mutableSetOf(),
            )

        val savedUser = userRepository.save(user)

        assignRolesToUser(savedUser.id!!, request.roles, assignedBy)

        return UserData(
            savedUser.id!!,
            savedUser.username,
            savedUser.email,
            request.roles.toList(),
        )
    }

    @Transactional
    fun createUsersBulk(
        request: UserBulkCreateRequest,
        assignedBy: UUID,
    ): UserBulkCreateResponse {
        val created = mutableListOf<UserResponse>()
        val failed = mutableListOf<BulkCreateFailure>()

        val validUsers = mutableListOf<UserEntity>()
        val roleAssignments = mutableListOf<Pair<Int, Set<UserRole>>>()

        request.users.forEachIndexed { index, userRequest ->
            try {
                validateUserUnique(userRequest.username, userRequest.password)

                val user =
                    UserEntity(
                        username = userRequest.username,
                        email = userRequest.email,
                        password = passwordEncoder.encode(userRequest.password)!!,
                        isActive = true,
                        roles = mutableSetOf(),
                    )
                validUsers.add(user)
                roleAssignments.add(Pair(index, userRequest.roles))
            } catch (e: Exception) {
                failed.add(
                    BulkCreateFailure(
                        index = index,
                        username = userRequest.username,
                        email = userRequest.email,
                        errors = listOf(e.message ?: "Unknown error"),
                    ),
                )
            }
        }

        val savedUsers = userRepository.saveAll(validUsers)

        savedUsers.forEachIndexed { index, savedUser ->
            try {
                assignRolesToUser(savedUser.id!!, roleAssignments[index].second, assignedBy)
                created.add(
                    UserResponse.fromDomain(
                        UserData(
                            savedUser.id!!,
                            savedUser.username,
                            savedUser.email,
                            savedUser.roles.map { it.id.role },
                        ),
                    ),
                )
            } catch (e: Exception) {
                userRepository.delete(savedUser)
                failed.add(
                    BulkCreateFailure(
                        index = roleAssignments[index].first,
                        username = savedUser.username,
                        email = savedUser.email,
                        errors = listOf("Failed to assign roles: ${e.message}"),
                    ),
                )
            }
        }

        return UserBulkCreateResponse(created = created, failed = failed)
    }

    fun getUserById(userId: UUID): UserData {
        val user =
            userRepository.findByIdOrNull(userId)
                ?: throw EntityNotFoundException("User with ID $userId not found")

        return UserData(
            user.id!!,
            user.username,
            user.email,
            user.roles.map { it.id.role },
        )
    }

    fun getCurrentUser(currentUserId: UUID): UserData = getUserById(currentUserId)

    @Transactional
    fun updateUser(
        userId: UUID,
        request: UserUpdateRequest,
        currentUserId: UUID,
    ): UserData {
        val user =
            userRepository.findById(userId).getOrNull()
                ?: throw EntityNotFoundException("User with ID $currentUserId does not exist")

        request.username?.let {
            if (it != user.username && userRepository.existsByUsername(it)) {
                throw UserAlreadyExists("Username '$it' already exists")
            }
            user.username = it
        }

        request.email?.let {
            if (it != user.email && userRepository.existsByEmail(it)) {
                throw UserAlreadyExists("Email '$it' already exists")
            }
            user.email = it
        }

        request.password?.let {
            user.password = passwordEncoder.encode(it)!!
        }

        request.isActive?.let {
            user.isActive = it
        }

        request.roles?.let {
            updateRoles(userId, UserRoleUpdateRequest(roles = it), currentUserId)
        }

        val savedUser = userRepository.save(user)

        return UserData(
            savedUser.id!!,
            savedUser.username,
            savedUser.email,
            savedUser.roles.map { it.id.role },
        )
    }

    @Transactional
    fun deactivateUser(userId: UUID) {
        val user = userRepository.findById(userId).get()
        user.isActive = false
        userRepository.save(user)
    }

    fun getUserRoles(userId: UUID): Set<UserRole> {
        if (!userRepository.existsById(userId)) {
            throw EntityNotFoundException("User with ID $userId not found")
        }
        return userRoleRepository.findRolesByUserId(userId).map { it.id.role }.toSet()
    }

    @Transactional
    fun updateRoles(
        userId: UUID,
        request: UserRoleUpdateRequest,
        assignedBy: UUID,
    ): UserData {
        val user = getUserById(userId)

        userRoleRepository.deleteAllByUserId(userId)

        assignRolesToUser(userId, request.roles, assignedBy)

        return user
    }

    private fun assignRolesToUser(
        userId: UUID,
        roles: Set<UserRole>,
        assignedByUserId: UUID?,
    ) {
        val user =
            userRepository.findByIdOrNull(userId)
                ?: throw EntityNotFoundException("User with ID $userId not found")

        val assignedByUser = if (assignedByUserId == null) null else userRepository.findByIdOrNull(assignedByUserId)

        val roleEntities =
            roles.map { role ->
                UserRoleEntity(
                    id =
                        UserRoleKey(
                            userId = user.id!!,
                            role = role,
                        ),
                    assignedBy = assignedByUser,
                    user = user,
                )
            }

        userRoleRepository.saveAll(roleEntities)
    }

    @Transactional
    fun getAllUsers(
        username: String? = null,
        email: String? = null,
        isActive: Boolean? = null,
        role: UserRole? = null,
        pageable: Pageable,
    ): Page<UserData> =
        userRepository.findAllWithFilters(username, email, isActive, role, pageable).map {
            UserData(
                it.id!!,
                it.username,
                it.email,
                it.roles.map { role -> role.id.role }.toList(),
            )
        }

    fun getUserWithCredentialValidation(
        login: String,
        password: String,
    ): UserData {
        val user =
            userRepository.findByEmail(login) ?: throw ServiceException(
                "Invalid credentials",
                HttpStatus.UNAUTHORIZED,
            )

        if (!passwordEncoder.matches(password, user.password)) {
            throw ServiceException(
                "Invalid credentials",
                HttpStatus.UNAUTHORIZED,
            )
        }

        return UserData(
            user.id!!,
            user.username,
            user.email,
            user.roles.map { it.id.role },
        )
    }

    fun existsByEmail(email: String): Boolean = userRepository.existsByEmail(email)
}
