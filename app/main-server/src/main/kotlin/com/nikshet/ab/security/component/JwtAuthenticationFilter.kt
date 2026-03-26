package com.nikshet.ab.security.component

import com.nikshet.ab.auth.service.TokensService
import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.entity.UserRole
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.*

@Component
class JwtAuthenticationFilter(
    private val tokensService: TokensService,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val tokenHeader = request.getHeader(HttpHeaders.AUTHORIZATION)
        if (tokenHeader != null && tokenHeader.startsWith("Bearer ")) {
            val token = tokenHeader.substring("Bearer ".length)

            val tokenClaims = tokensService.validateToken(token)

            val context = SecurityContextHolder.getContext()
            val user =
                UserData(
                    id = UUID.fromString(tokenClaims.get("sub", String::class.java)),
                    username = tokenClaims.get("username", String::class.java),
                    email = tokenClaims.get("email", String::class.java),
                    roles = (tokenClaims.get("roles", ArrayList::class.java)).map { UserRole.fromString(it as String) },
                )
            context.authentication =
                UsernamePasswordAuthenticationToken(
                    user,
                    token,
                    user.authorities,
                )
        }

        filterChain.doFilter(request, response)
    }
}
