package com.nikshet.ab.event.controller

import com.nikshet.ab.event.domain.CreateEventTypeCommand
import com.nikshet.ab.event.domain.EventTypeDomain
import com.nikshet.ab.event.domain.UpdateEventTypeCommand
import com.nikshet.ab.event.dto.request.EventTypeCreateRequest
import com.nikshet.ab.event.dto.request.EventTypeUpdateRequest
import com.nikshet.ab.event.dto.response.EventTypeResponse
import com.nikshet.ab.event.service.EventTypeService
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
@RequestMapping("/api/v1/events")
class EventTypeController(
    private val eventTypeService: EventTypeService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @GetMapping
    fun getAllEventTypes(
        @RequestParam(required = false) isActive: Boolean?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): Page<EventTypeResponse> {
        logger.trace("Handling get all event types request")
        return eventTypeService.getAllEventTypes(isActive, pageable).map { it.toResponse() }
    }

    @GetMapping("/{id}")
    fun getEventTypeById(
        @PathVariable id: UUID,
    ): EventTypeResponse {
        logger.trace("Handling get event type by ID: {}", id)
        return eventTypeService.getEventTypeById(id).toResponse()
    }

    @GetMapping("/key/{eventKey}")
    fun getEventTypeByKey(
        @PathVariable eventKey: String,
    ): EventTypeResponse {
        logger.trace("Handling get event type by key: {}", eventKey)
        return eventTypeService.getEventTypeByKey(eventKey).toResponse()
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun createEventType(
        @Valid @RequestBody request: EventTypeCreateRequest,
    ): EventTypeResponse {
        logger.info("Creating event type request for key: {}", request.eventKey)
        val command =
            CreateEventTypeCommand(
                eventKey = request.eventKey,
                name = request.name,
                description = request.description,
                validationSchema = request.validationSchema,
            )
        return eventTypeService.createEventType(command).toResponse()
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun updateEventType(
        @PathVariable id: UUID,
        @Valid @RequestBody request: EventTypeUpdateRequest,
    ): EventTypeResponse {
        logger.trace("Handling update event type request for id: {}", id)
        val command =
            UpdateEventTypeCommand(
                id = id,
                name = request.name,
                description = request.description,
                validationSchema = request.validationSchema,
                isActive = request.isActive,
            )
        return eventTypeService.updateEventType(command).toResponse()
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('Admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun archiveEventType(
        @PathVariable id: UUID,
    ) {
        logger.info("Archiving event type request for id: {}", id)
        eventTypeService.archiveEventType(id)
    }

    private fun EventTypeDomain.toResponse() =
        EventTypeResponse(
            id = id,
            eventKey = eventKey,
            name = name,
            description = description,
            validationSchema = validationSchema,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
}
