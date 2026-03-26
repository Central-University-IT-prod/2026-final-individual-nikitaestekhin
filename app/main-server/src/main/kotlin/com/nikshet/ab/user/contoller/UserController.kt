package com.nikshet.ab.user.contoller

import com.nikshet.ab.auth.annotation.CurrentUser
import com.nikshet.ab.security.exception.AccessDeniedException
import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.dto.request.UserBulkCreateRequest
import com.nikshet.ab.user.dto.request.UserCreateRequest
import com.nikshet.ab.user.dto.request.UserRoleUpdateRequest
import com.nikshet.ab.user.dto.request.UserUpdateRequest
import com.nikshet.ab.user.dto.response.UserBulkCreateResponse
import com.nikshet.ab.user.dto.response.UserResponse
import com.nikshet.ab.user.entity.UserRole
import com.nikshet.ab.user.service.UserService
import jakarta.transaction.Transactional
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
@RequestMapping("/api/v1/users")
class UserController(
    private val userService: UserService,
) {
    private val logger = LoggerFactory.getLogger(this.javaClass)

    @PostMapping
    @PreAuthorize("hasAuthority('Admin')")
    @ResponseStatus(HttpStatus.CREATED)
    fun createUser(
        @Valid @RequestBody request: UserCreateRequest,
        @CurrentUser currentUserId: UUID,
    ): UserResponse {
        logger.info("Admin '{}' is creating user with username: '{}'", currentUserId, request.username)
        val user = userService.createUser(request, currentUserId)
        logger.info("User created successfully: userId={}, createdBy={}", user.getId(), currentUserId)
        return UserResponse.fromDomain(user)
    }

    @PostMapping("/bulk")
    @PreAuthorize("hasAuthority('Admin')")
    @ResponseStatus(HttpStatus.CREATED)
    fun createUsersBulk(
        @Valid @RequestBody request: UserBulkCreateRequest,
        @CurrentUser currentUserId: UUID,
    ): UserBulkCreateResponse {
        logger.info("Admin '{}' initiated bulk user creation ({} users)", currentUserId, request.users.size)
        val response = userService.createUsersBulk(request, currentUserId)
        logger.info(
            "Bulk user creation completed: {} succeeded, {} failed",
            response.created.size,
            response.failed.size,
        )
        return response
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    fun getCurrentUser(
        @CurrentUser currentUserId: UUID,
    ): UserResponse {
        logger.debug("User '{}' requested their own profile", currentUserId)
        val user = userService.getCurrentUser(currentUserId)
        return UserResponse.fromDomain(user)
    }

    @GetMapping("/{userId}")
    @PreAuthorize(
        "hasAuthority('Admin') " +
            "or @userController.isSameUser(authentication, #userId)",
    )
    fun getUserById(
        @PathVariable userId: UUID,
    ): UserResponse {
        logger.debug("Fetching user profile: userId={}", userId)
        val user = userService.getUserById(userId)
        return UserResponse.fromDomain(user)
    }

    @PutMapping("/{userId}")
    @PreAuthorize(
        "hasAuthority('Admin') " +
            "or @userController.isSameUser(authentication, #userId)",
    )
    fun updateUser(
        @PathVariable userId: UUID,
        @Valid @RequestBody request: UserUpdateRequest,
        @CurrentUser currentUser: UserData,
    ): UserResponse {
        val currentUserId = currentUser.getId()
        val isAdmin = currentUser.getRoles().contains(UserRole.ADMIN)

        if (!isAdmin && request.roles != null) {
            logger.warn("Non-admin user '{}' attempted to update roles for user '{}'", currentUserId, userId)
            throw AccessDeniedException("Only ADMIN can update user roles")
        }

        if (!isAdmin && request.isActive == false && userId == currentUserId) {
            logger.warn("User '{}' attempted to deactivate their own account", currentUserId)
            throw AccessDeniedException("Cannot deactivate your own account")
        }

        logger.info("Updating user '{}' by '{}', admin={}", userId, currentUserId, isAdmin)
        val user = userService.updateUser(userId, request, currentUserId)
        logger.info("User updated successfully: userId={}", userId)
        return UserResponse.fromDomain(user)
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize("hasAuthority('Admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deactivateUser(
        @PathVariable userId: UUID,
        @CurrentUser currentUserId: UUID,
    ) {
        if (userId == currentUserId) {
            logger.warn("Admin '{}' attempted to deactivate their own account", currentUserId)
            throw AccessDeniedException("Cannot deactivate your own account")
        }

        logger.info("Admin '{}' is deactivating user '{}'", currentUserId, userId)
        userService.deactivateUser(userId)
        logger.info("User deactivated successfully: userId={}", userId)
    }

    @GetMapping("/{userId}/roles")
    @PreAuthorize(
        "hasAnyAuthority('Admin', 'Approver', 'Viewer') " +
            "or @userController.isSameUser(authentication, #userId)",
    )
    fun getUserRoles(
        @PathVariable userId: UUID,
    ): Set<UserRole> {
        logger.debug("Fetching roles for user: userId={}", userId)
        val roles = userService.getUserRoles(userId)
        return roles
    }

    @PutMapping("/{userId}/roles")
    @PreAuthorize("hasAuthority('Admin')")
    @Transactional
    fun updateUserRoles(
        @PathVariable userId: UUID,
        @Valid @RequestBody request: UserRoleUpdateRequest,
        @CurrentUser currentUserId: UUID,
    ): ResponseEntity<Set<UserRole>> {
        logger.info("Admin '{}' updating roles for user '{}': new roles={}", currentUserId, userId, request.roles)
        userService.updateRoles(userId, request, currentUserId)
        val roles = userService.getUserRoles(userId)
        logger.info("Roles updated successfully for user '{}'", userId)
        return ResponseEntity(roles, HttpStatus.OK)
    }

    @GetMapping
    @PreAuthorize("hasAuthority('Admin')")
    fun getAllUsers(
        @RequestParam(required = false) username: String?,
        @RequestParam(required = false) email: String?,
        @RequestParam(required = false) isActive: Boolean?,
        @RequestParam(required = false) role: String?,
        @PageableDefault(
            size = 20,
            page = 0,
            sort = ["createdAt"],
        ) pageable: Pageable,
    ): ResponseEntity<Page<UserResponse>> {
        val roleEnum = role?.let { UserRole.fromString(it) }
        val usersPage = userService.getAllUsers(username, email, isActive, roleEnum, pageable)
        val responsePage = usersPage.map { UserResponse.fromDomain(it) }
        return ResponseEntity(responsePage, HttpStatus.OK)
    }

    fun isSameUser(
        authentication: Authentication,
        userId: UUID,
    ): Boolean {
        logger.debug(
            "Checking if authenticated user matches target user: authPrincipal={}, targetUserId={}",
            authentication.principal!!::class.simpleName,
            userId,
        )

        return (authentication.principal as UserData).getId() == userId
    }
}
