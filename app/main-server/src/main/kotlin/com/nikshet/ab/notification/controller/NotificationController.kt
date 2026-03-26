package com.nikshet.ab.notification.controller

import com.nikshet.ab.notification.domain.*
import com.nikshet.ab.notification.dto.request.NotificationChannelCreateRequest
import com.nikshet.ab.notification.dto.request.NotificationChannelUpdateRequest
import com.nikshet.ab.notification.dto.request.NotificationRuleCreateRequest
import com.nikshet.ab.notification.dto.request.NotificationRuleUpdateRequest
import com.nikshet.ab.notification.dto.response.NotificationChannelResponse
import com.nikshet.ab.notification.dto.response.NotificationRuleResponse
import com.nikshet.ab.notification.entity.NotificationRuleEntity
import com.nikshet.ab.notification.service.NotificationService
import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController(
    private val notificationService: NotificationService,
) {
    @GetMapping("/channels")
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun getAllChannels(
        @RequestParam(required = false) type: NotificationChannelDomain.ChannelType?,
        @RequestParam(required = false) isActive: Boolean?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): Page<NotificationChannelResponse> {
        val page = notificationService.getAllChannels(type, isActive, pageable)
        return page.map { NotificationChannelResponse.fromDomain(it) }
    }

    @GetMapping("/channels/{id}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun getChannelById(
        @PathVariable id: UUID,
    ): NotificationChannelResponse {
        val domain = notificationService.getChannelById(id)
        return NotificationChannelResponse.fromDomain(domain)
    }

    @PostMapping("/channels")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.CREATED)
    fun createChannel(
        @Valid @RequestBody request: NotificationChannelCreateRequest,
    ): NotificationChannelResponse {
        val command =
            CreateNotificationChannelCommand(
                type = request.type,
                address = request.address,
                name = request.name,
                isActive = request.isActive,
            )
        val domain = notificationService.createChannel(command)
        return NotificationChannelResponse.fromDomain(domain)
    }

    @PutMapping("/channels/{id}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun updateChannel(
        @PathVariable id: UUID,
        @Valid @RequestBody request: NotificationChannelUpdateRequest,
    ): ResponseEntity<NotificationChannelResponse> {
        val command =
            UpdateNotificationChannelCommand(
                id = id,
                address = request.address,
                name = request.name,
                isActive = request.isActive,
            )
        val domain = notificationService.updateChannel(command)
        return ResponseEntity.ok(NotificationChannelResponse.fromDomain(domain))
    }

    @DeleteMapping("/channels/{id}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteChannel(
        @PathVariable id: UUID,
    ) {
        notificationService.deleteChannel(id)
    }

    @GetMapping("/rules")
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun getAllRules(
        @RequestParam(required = false) eventType: String?,
        @RequestParam(required = false) severity: NotificationRuleEntity.Severity?,
        @RequestParam(required = false) featureId: UUID?,
        @RequestParam(required = false) isActive: Boolean?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): Page<NotificationRuleResponse> {
        val page = notificationService.getAllRules(eventType, severity, featureId, isActive, pageable)
        return page.map { NotificationRuleResponse.fromDomain(it) }
    }

    @GetMapping("/rules/{id}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun getRuleById(
        @PathVariable id: UUID,
    ): NotificationRuleResponse {
        val domain = notificationService.getRuleById(id)
        return NotificationRuleResponse.fromDomain(domain)
    }

    @PostMapping("/rules")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.CREATED)
    fun createRule(
        @Valid @RequestBody request: NotificationRuleCreateRequest,
    ): NotificationRuleResponse {
        val command =
            CreateNotificationRuleCommand(
                name = request.name,
                eventType = request.eventType,
                severity = request.severity?.let { NotificationRuleDomain.Severity.valueOf(it.name) },
                featureId = request.featureId,
                reviewGroupId = request.reviewGroupId,
                messageTemplate = request.messageTemplate,
                rateLimit = request.rateLimit,
                rateLimitWindowSec = request.rateLimitWindowSec,
                channelIds = request.channelIds,
                isActive = request.isActive,
            )
        val domain = notificationService.createRule(command)
        return NotificationRuleResponse.fromDomain(domain)
    }

    @PutMapping("/rules/{id}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    fun updateRule(
        @PathVariable id: UUID,
        @Valid @RequestBody request: NotificationRuleUpdateRequest,
    ): ResponseEntity<NotificationRuleResponse> {
        val command =
            UpdateNotificationRuleCommand(
                id = id,
                name = request.name,
                eventType = request.eventType,
                severity = request.severity?.let { NotificationRuleDomain.Severity.valueOf(it.name) },
                featureId = request.featureId,
                reviewGroupId = request.reviewGroupId,
                messageTemplate = request.messageTemplate,
                rateLimit = request.rateLimit,
                rateLimitWindowSec = request.rateLimitWindowSec,
                channelIds = request.channelIds,
                isActive = request.isActive,
            )
        val domain = notificationService.updateRule(command)
        return ResponseEntity.ok(NotificationRuleResponse.fromDomain(domain))
    }

    @DeleteMapping("/rules/{id}")
    @PreAuthorize("hasAnyAuthority('Admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteRule(
        @PathVariable id: UUID,
    ) {
        notificationService.deleteRule(id)
    }
}
