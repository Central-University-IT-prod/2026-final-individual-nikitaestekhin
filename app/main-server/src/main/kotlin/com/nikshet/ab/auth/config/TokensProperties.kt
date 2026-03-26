package com.nikshet.ab.auth.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.bind.ConstructorBinding
import java.time.Duration

@ConfigurationProperties(prefix = "tokens")
data class TokensProperties
    @ConstructorBinding
    constructor(
        var secret: String,
        var accessTokenExpiration: Duration = Duration.ofMinutes(15),
        var refreshTokenExpiration: Duration = Duration.ofDays(7),
        var issuer: String = "ab-platform",
    )
