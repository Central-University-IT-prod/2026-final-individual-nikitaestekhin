package com.nikshet.ab.auth.service

import com.nikshet.ab.auth.dto.request.LoginRequest
import com.nikshet.ab.auth.dto.response.AuthResponse
import com.nikshet.ab.auth.entity.RefreshTokenSessionEntity
import com.nikshet.ab.auth.repository.RefreshTokenSessionRepository
import com.nikshet.ab.security.exception.UnauthorizedException
import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.service.UserService
import jakarta.transaction.Transactional
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.util.*

@Service
class AuthService(
    private val tokenService: TokensService,
    private val userService: UserService,
    private val refreshTokenSessionRepository: RefreshTokenSessionRepository,
) {
    private val logger = LoggerFactory.getLogger(this.javaClass)

    @Transactional
    fun login(request: LoginRequest): AuthResponse {
        logger.info("Login attempt for email: '{}'", request.email)

        val user = authenticate(request.email, request.password)
        logger.debug("User authenticated successfully: userId={}", user.getId())

        val accessToken = tokenService.generateAccessToken(user.getId(), user)
        val refreshToken = createRefreshTokenWithSession(user.getId())

        logger.info("Login successful for user: userId={}", user.getId())
        return AuthResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresIn = tokenService.getAccessTokenExpiresIn() / 1000,
            refreshTokenExpiresIn = tokenService.getRefreshTokenExpiresIn() / 1000,
            user =
                AuthResponse.UserInfo(
                    id = user.getId(),
                    username = user.getEmail(),
                    email = user.getEmail(),
                    roles = userService.getUserRoles(user.getId()),
                ),
        )
    }

    @Transactional
    fun refreshToken(refreshToken: String): AuthResponse {
        logger.debug("Refresh token request received")

        val tokenClaims = tokenService.validateToken(refreshToken)

        if (tokenClaims.get("type", String::class.java) != "refresh") {
            logger.warn(
                "Invalid token type provided for refresh: expected='refresh', actual='{}'",
                tokenClaims.get("type", String::class.java),
            )
            throw UnauthorizedException()
        }

        val tokenId = tokenClaims.get("token_id", String::class.java)
        val userId = UUID.fromString(tokenClaims.get("sub", String::class.java))

        logger.debug("Validating refresh token: tokenId={}, userId={}", tokenId, userId)

        if (refreshTokenSessionRepository.findById(UUID.fromString(tokenId)).isEmpty) {
            logger.warn("Refresh token not found or already invalidated: tokenId={}", tokenId)
            throw UnauthorizedException()
        }

        val user = userService.getUserById(userId)
        logger.debug("User fetched for token refresh: userId={}", userId)

        val newAccessToken = tokenService.generateAccessToken(userId, user)
        val newRefreshToken = createRefreshTokenWithSession(userId)

        logger.info("Token refreshed successfully for user: userId={}", userId)
        return AuthResponse(
            accessToken = newAccessToken,
            refreshToken = newRefreshToken,
            expiresIn = tokenService.getAccessTokenExpiresIn() / 1000,
            refreshTokenExpiresIn = tokenService.getRefreshTokenExpiresIn() / 1000,
            user =
                AuthResponse.UserInfo(
                    id = user.getId(),
                    username = user.getUsername(),
                    email = user.getEmail(),
                    roles = userService.getUserRoles(userId),
                ),
        )
    }

    @Transactional
    fun logout(refreshToken: String) {
        logger.debug("Logout requested via refresh token")

        val tokenClaims = tokenService.validateToken(refreshToken)
        val tokenId = tokenClaims.get("token_id", String::class.java)
        val userId = UUID.fromString(tokenClaims.get("sub", String::class.java))

        logger.info("Invalidating refresh token session: tokenId={}, userId={}", tokenId, userId)
        validateAndDeleteRefreshToken(UUID.fromString(tokenId))

        logger.info("User logged out successfully: userId={}", userId)
    }

    private fun createRefreshTokenWithSession(userId: UUID): String {
        val tokenId = UUID.randomUUID()
        val refreshTokenData = tokenService.generateRefreshToken(userId, tokenId)
        val refreshToken = refreshTokenData.first
        val refreshTokenExpired = refreshTokenData.second

        refreshTokenSessionRepository.save(
            RefreshTokenSessionEntity(
                id = tokenId,
                userId = userId,
                expiresAt = refreshTokenExpired.toInstant(),
            ),
        )

        logger.debug(
            "Refresh token session created: tokenId={}, userId={}, expiresAt={}",
            tokenId,
            userId,
            refreshTokenExpired,
        )
        return refreshToken
    }

    private fun validateAndDeleteRefreshToken(tokenId: UUID) {
        if (refreshTokenSessionRepository.findById(tokenId).isEmpty) {
            logger.warn("Attempt to delete non-existent refresh token session: tokenId={}", tokenId)
            throw UnauthorizedException()
        }

        refreshTokenSessionRepository.deleteById(tokenId)
        logger.debug("Refresh token session deleted: tokenId={}", tokenId)
    }

    private fun authenticate(
        email: String,
        password: String,
    ): UserData {
        logger.debug("Authenticating user with email: '{}'", email)
        return try {
            userService.getUserWithCredentialValidation(email, password)
        } catch (ex: Exception) {
            logger.warn("Authentication failed for email: '{}'", email, ex)
            throw ex
        }
    }
}
