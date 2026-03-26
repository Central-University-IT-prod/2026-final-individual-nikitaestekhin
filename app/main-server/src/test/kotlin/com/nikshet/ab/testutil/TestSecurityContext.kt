package com.nikshet.ab.testutil

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder

fun <T> withAuth(
    user: com.nikshet.ab.user.domain.UserData,
    block: () -> T,
): T {
    val originalAuth = SecurityContextHolder.getContext().authentication
    try {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user, null, user.authorities)
        return block()
    } finally {
        SecurityContextHolder.getContext().authentication = originalAuth
    }
}

fun withAuth(user: com.nikshet.ab.user.domain.UserData) {
    SecurityContextHolder.getContext().authentication =
        UsernamePasswordAuthenticationToken(user, null, user.authorities)
}

fun clearAuth() {
    SecurityContextHolder.clearContext()
}
