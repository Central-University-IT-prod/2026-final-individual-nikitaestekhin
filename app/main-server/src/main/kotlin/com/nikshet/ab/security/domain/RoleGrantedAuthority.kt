package com.nikshet.ab.security.domain

import com.nikshet.ab.user.entity.UserRole
import org.springframework.security.core.GrantedAuthority

class RoleGrantedAuthority(
    val role: UserRole,
) : GrantedAuthority {
    override fun getAuthority(): String = role.displayName
}
