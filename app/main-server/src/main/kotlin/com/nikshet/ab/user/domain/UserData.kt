package com.nikshet.ab.user.domain

import com.nikshet.ab.security.domain.RoleGrantedAuthority
import com.nikshet.ab.user.entity.UserRole
import org.springframework.security.core.userdetails.UserDetails
import java.util.UUID

class UserData(
    private val id: UUID,
    private val username: String,
    private val email: String,
    private val roles: List<UserRole>,
) : UserDetails {
    override fun getAuthorities(): Collection<RoleGrantedAuthority> = roles.map { RoleGrantedAuthority(it) }

    override fun getPassword(): String? = null

    override fun getUsername(): String = username

    fun getEmail(): String = email

    fun getId(): UUID = id

    fun getRoles(): List<UserRole> = roles
}
