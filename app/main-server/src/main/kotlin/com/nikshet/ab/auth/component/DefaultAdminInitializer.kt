package com.nikshet.ab.auth.component

import com.nikshet.ab.user.dto.request.UserCreateRequest
import com.nikshet.ab.user.entity.UserRole
import com.nikshet.ab.user.service.UserService
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component

@Component
class DefaultAdminInitializer(
    private val userService: UserService,
    @Value($$"${app.default-admin.email}")
    private val defaultEmail: String,
    @Value($$"${app.default-admin.username}")
    private val defaultUsername: String,
    @Value($$"${app.default-admin.password}")
    private val defaultPassword: String,
) : ApplicationRunner {
    val logger: Logger = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) {
        if (!userService.existsByEmail(defaultEmail)) {
            userService.createUser(
                UserCreateRequest(
                    defaultUsername,
                    defaultEmail,
                    defaultPassword,
                    setOf(UserRole.ADMIN),
                ),
                assignedBy = null,
            )
            logger.info("Default admin user created: $defaultUsername")
        }
    }
}
