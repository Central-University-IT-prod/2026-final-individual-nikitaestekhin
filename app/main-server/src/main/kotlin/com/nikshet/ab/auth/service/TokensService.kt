package com.nikshet.ab.auth.service

import com.nikshet.ab.auth.config.TokensProperties
import com.nikshet.ab.security.exception.UnauthorizedException
import com.nikshet.ab.user.domain.UserData
import io.jsonwebtoken.Claims
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.stereotype.Service
import java.util.Date
import java.util.UUID

@Service
class TokensService(
    private val tokensProperties: TokensProperties,
) {
    private val key = Keys.hmacShaKeyFor(tokensProperties.secret.toByteArray())

    fun generateAccessToken(
        userId: UUID,
        userData: UserData,
    ): String {
        val now = Date()
        return Jwts
            .builder()
            .claims(
                Jwts
                    .claims()
                    .subject(userId.toString())
                    .expiration(Date(now.time + tokensProperties.accessTokenExpiration.toMillis()))
                    .issuedAt(now)
                    .build(),
            ).claims(
                mapOf(
                    "type" to "access",
                    "username" to userData.username,
                    "email" to userData.getEmail(),
                    "roles" to userData.getRoles().map { it.displayName },
                ),
            ).signWith(key, Jwts.SIG.HS256)
            .compact()
    }

    fun generateRefreshToken(
        userId: UUID,
        tokenId: UUID,
    ): Pair<String, Date> {
        val now = Date()
        val expiredAt = Date(now.time + tokensProperties.refreshTokenExpiration.toMillis())
        val token =
            Jwts
                .builder()
                .claims(
                    Jwts
                        .claims()
                        .subject(userId.toString())
                        .expiration(expiredAt)
                        .issuedAt(now)
                        .build(),
                ).claims(
                    mapOf(
                        "type" to "refresh",
                        "token_id" to tokenId.toString(),
                    ),
                ).signWith(key, Jwts.SIG.HS256)
                .compact()

        return Pair(token, expiredAt)
    }

    fun validateToken(token: String): Claims {
        try {
            return Jwts
                .parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .payload
        } catch (_: Exception) {
            throw UnauthorizedException()
        }
    }

    fun getAccessTokenExpiresIn(): Long = tokensProperties.accessTokenExpiration.toMillis()

    fun getRefreshTokenExpiresIn(): Long = tokensProperties.refreshTokenExpiration.toMillis()
}
