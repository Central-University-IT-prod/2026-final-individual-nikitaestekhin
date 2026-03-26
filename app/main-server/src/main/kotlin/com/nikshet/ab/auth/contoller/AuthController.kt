package com.nikshet.ab.auth.contoller

import com.nikshet.ab.auth.dto.request.LoginRequest
import com.nikshet.ab.auth.dto.request.LogoutRequest
import com.nikshet.ab.auth.dto.request.RefreshTokenRequest
import com.nikshet.ab.auth.dto.response.AuthResponse
import com.nikshet.ab.auth.service.AuthService
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(
    private val authService: AuthService,
) {
    private val logger = LoggerFactory.getLogger(this.javaClass)

    @PostMapping("/login")
    fun login(
        @Valid @RequestBody request: LoginRequest,
    ): AuthResponse {
        logger.info("Login request received for email: '{}'", request.email)
        val authResponse = authService.login(request)
        logger.info("Login successful for user ID: {}", authResponse.user.id)
        return authResponse
    }

    @PostMapping("/refresh")
    fun refreshToken(
        @Valid @RequestBody request: RefreshTokenRequest,
    ): AuthResponse {
        logger.debug("Refresh token request received")
        val authResponse = authService.refreshToken(request.refreshToken)
        logger.info("Token refreshed successfully for user ID: {}", authResponse.user.id)
        return authResponse
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun logout(
        @Valid @RequestBody request: LogoutRequest,
    ) {
        logger.debug("Logout request received")
        authService.logout(request.refreshToken)
        logger.info("User logged out successfully")
    }
}
