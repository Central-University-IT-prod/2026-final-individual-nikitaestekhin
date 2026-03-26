package com.nikshet.ab.health.contoller

import com.nikshet.ab.health.dto.HealthResponseDto
import jakarta.annotation.security.PermitAll
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class HealthCheckController {
    @GetMapping("/api/v1/health")
    @PermitAll
    fun healthCheck(): HealthResponseDto = HealthResponseDto("health")

    @GetMapping("/api/v1/ready")
    @PermitAll
    fun readyCheck(): HealthResponseDto = HealthResponseDto("health")
}
