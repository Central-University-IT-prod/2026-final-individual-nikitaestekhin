package com.nikshet.ab.rollout.controller

import com.nikshet.ab.rollout.dto.response.RolloutStatusResponse
import com.nikshet.ab.rollout.service.RolloutService
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/v1/rollouts")
class RolloutController(
    private val rolloutService: RolloutService
) {
    @PreAuthorize("hasAnyAuthority('Admin')")
    @GetMapping("/{experimentId}/status")
    fun getRolloutStatus(@PathVariable experimentId: UUID): ResponseEntity<RolloutStatusResponse> {
        val status = rolloutService.getRolloutStatus(experimentId)
        
        return status?.let {
            ResponseEntity.ok(it)
        } ?: ResponseEntity.notFound().build()
    }

    @DeleteMapping("/{experimentId}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun updateRolloutEnabled(
        @PathVariable experimentId: UUID,
    ): ResponseEntity<RolloutStatusResponse> {
        val config = rolloutService.disableRolloutEnabled(experimentId)
        
        return config?.let {
            rolloutService.getRolloutStatus(experimentId)?.let { status ->
                ResponseEntity.ok(status)
            }
        } ?: ResponseEntity.notFound().build()
    }
}
