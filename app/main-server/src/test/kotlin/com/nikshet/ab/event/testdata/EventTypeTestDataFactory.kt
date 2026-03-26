package com.nikshet.ab.event.testdata

import com.nikshet.ab.event.domain.CreateEventTypeCommand
import com.nikshet.ab.event.domain.EventTypeDomain
import com.nikshet.ab.event.domain.UpdateEventTypeCommand
import com.nikshet.ab.event.dto.request.EventTypeCreateRequest
import com.nikshet.ab.event.dto.request.EventTypeUpdateRequest
import com.nikshet.ab.event.dto.response.EventTypeResponse
import java.time.ZonedDateTime
import java.util.*

object EventTypeTestDataFactory {
    fun validEventTypeCreateRequest(
        eventKey: String = "button_clicked",
        name: String = "Button Click Event",
        description: String? = "Tracks button click events",
        validationSchema: Map<String, Any> = createValidSchemaMap(),
    ): EventTypeCreateRequest =
        EventTypeCreateRequest(
            eventKey = eventKey,
            name = name,
            description = description,
            validationSchema = validationSchema,
        )

    fun validEventTypeUpdateRequest(
        name: String? = "Updated Event Name",
        description: String? = "Updated description",
        validationSchema: Map<String, Any>? = null,
        isActive: Boolean? = true,
    ): EventTypeUpdateRequest =
        EventTypeUpdateRequest(
            name = name,
            description = description,
            validationSchema = validationSchema,
            isActive = isActive,
        )

    fun validCreateEventTypeCommand(
        eventKey: String = "purchase_completed",
        name: String = "Purchase Event",
        description: String? = "Tracks purchase completions",
        validationSchema: Map<String, Any> = createValidSchemaMap(),
    ): CreateEventTypeCommand =
        CreateEventTypeCommand(
            eventKey = eventKey,
            name = name,
            description = description,
            validationSchema = validationSchema,
        )

    fun validUpdateEventTypeCommand(
        id: UUID = UUID.randomUUID(),
        name: String? = "Updated Name",
        description: String? = "Updated description",
        validationSchema: Map<String, Any>? = null,
        isActive: Boolean? = true,
    ): UpdateEventTypeCommand =
        UpdateEventTypeCommand(
            id = id,
            name = name,
            description = description,
            validationSchema = validationSchema,
            isActive = isActive,
        )

    fun createEventTypeDomain(
        id: UUID = UUID.randomUUID(),
        eventKey: String = "test_event",
        name: String = "Test Event Type",
        description: String? = "Test description",
        validationSchema: Map<String, Any> = createValidSchemaMap(),
        isActive: Boolean = true,
    ): EventTypeDomain =
        EventTypeDomain(
            id = id,
            eventKey = eventKey,
            name = name,
            description = description,
            validationSchema = validationSchema,
            isActive = isActive,
            createdAt = ZonedDateTime.now(),
            updatedAt = ZonedDateTime.now(),
        )

    fun createEventTypeResponse(
        id: UUID = UUID.randomUUID(),
        eventKey: String = "test_event",
        name: String = "Test Event Type",
        description: String? = "Test description",
        validationSchema: Map<String, Any> = createValidSchemaMap(),
        isActive: Boolean = true,
    ): EventTypeResponse =
        EventTypeResponse(
            id = id,
            eventKey = eventKey,
            name = name,
            description = description,
            validationSchema = validationSchema,
            isActive = isActive,
            createdAt = ZonedDateTime.now(),
            updatedAt = ZonedDateTime.now(),
        )

    fun createValidSchemaMap(): Map<String, Any> =
        mapOf(
            "type" to "object",
            "\$schema" to "http://json-schema.org/draft-07/schema#",
            "properties" to
                mapOf(
                    "userId" to mapOf("type" to "string"),
                    "timestamp" to mapOf("type" to "integer"),
                    "metadata" to
                        mapOf(
                            "type" to "object",
                            "properties" to
                                mapOf(
                                    "source" to mapOf("type" to "string"),
                                    "version" to mapOf("type" to "integer"),
                                ),
                        ),
                ),
            "required" to listOf("userId", "timestamp"),
        )

    fun createInvalidSchemaMap(): Map<String, Any> =
        mapOf(
            "type" to "invalid",
            "\$ref" to "http://external.com/schema.json",
        )

    fun createEmptySchemaMap(): Map<String, Any> =
        mapOf(
            "type" to "object",
            "properties" to emptyMap<String, Any>(),
        )
}
