package com.nikshet.ab.event.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.event.domain.CreateEventTypeCommand
import com.nikshet.ab.event.domain.EventTypeDomain
import com.nikshet.ab.event.domain.UpdateEventTypeCommand
import com.nikshet.ab.event.entity.EventTypeEntity
import com.nikshet.ab.event.exception.EventTypeAlreadyExistsException
import com.nikshet.ab.event.repository.EventTypeRepository
import com.nikshet.ab.proto.SchemaValidationProto
import com.nikshet.ab.proto.SchemaValidationServiceGrpc
import io.grpc.StatusRuntimeException
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.util.*

@Service
class EventTypeService(
    private val repository: EventTypeRepository,
    private val schemaValidationService: SchemaValidationServiceGrpc.SchemaValidationServiceBlockingStub,
) {
    private val logger: Logger = LoggerFactory.getLogger(javaClass)
    private val objectMapper = jacksonObjectMapper()

    @Transactional(readOnly = true)
    fun getAllEventTypes(
        isActive: Boolean?,
        pageable: Pageable,
    ): Page<EventTypeDomain> {
        val page =
            when (isActive) {
                null -> repository.findAll(pageable)
                else -> repository.findAllByIsActive(pageable, isActive)
            }.map { it.toDomain() }
        return page
    }

    @Transactional(readOnly = true)
    fun getEventTypeById(id: UUID): EventTypeDomain {
        val entity =
            repository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Event type with id '$id' not found") }
        return entity.toDomain()
    }

    @Transactional(readOnly = true)
    fun getEventTypeByKey(eventKey: String): EventTypeDomain {
        val entity =
            repository
                .findByEventKeyAndIsActiveTrue(eventKey)
                .orElseThrow { EntityNotFoundException("Active event type with key '$eventKey' not found") }
        return entity.toDomain()
    }

    @Transactional
    fun createEventType(command: CreateEventTypeCommand): EventTypeDomain {
        if (repository.existsByEventKey(command.eventKey)) {
            logger.info("Event type creation failed: key already exists '{}'", command.eventKey)
            throw EventTypeAlreadyExistsException("Event type with key '${command.eventKey}' already exists")
        }

        validateJsonSchema(command.validationSchema, command.eventKey)

        val entity =
            EventTypeEntity(
                eventKey = command.eventKey,
                name = command.name,
                description = command.description,
                validationSchema = command.validationSchema,
                isActive = true,
            )

        val saved = repository.save(entity)
        logger.info("Event type created: id={}, key={}", saved.id, saved.eventKey)
        return saved.toDomain()
    }

    @Transactional
    fun updateEventType(command: UpdateEventTypeCommand): EventTypeDomain {
        val entity =
            repository
                .findById(command.id)
                .orElseThrow { EntityNotFoundException("Event type with id '${command.id}' not found") }

        command.name?.let {
            entity.name = it
        }
        command.description?.let {
            entity.description = it
        }
        command.isActive?.let {
            entity.isActive = it
        }

        command.validationSchema?.let { newSchema ->
            validateJsonSchema(newSchema, entity.eventKey)
            entity.validationSchema = newSchema
        }

        val updated = repository.save(entity)
        logger.info("Event type updated: id={}, key={}", updated.id, updated.eventKey)
        return updated.toDomain()
    }

    @Transactional
    fun archiveEventType(id: UUID) {
        val entity =
            repository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Event type with id '$id' not found") }

        if (!entity.isActive) {
            logger.trace("Event type already archived")
            return
        }

        entity.isActive = false
        repository.save(entity)
        logger.info("Event type archived: id={}, key={}", id, entity.eventKey)
    }

    private fun validateJsonSchema(
        schemaNode: Map<String, Any>,
        eventKey: String,
    ) {
        val schemaJson: String = objectMapper.writeValueAsString(schemaNode)

        val request =
            SchemaValidationProto.ValidateSchemaRequest
                .newBuilder()
                .setSchemaJson(schemaJson)
                .build()

        val response =
            try {
                schemaValidationService.validateSchema(request)
            } catch (e: StatusRuntimeException) {
                logger.error("Schema validation service error for event '{}'", eventKey, e)
                throw ServiceException(
                    "Schema validation service unavailable. Please try again later.",
                    HttpStatus.SERVICE_UNAVAILABLE,
                )
            }

        if (!response.isValid) {
            val errorMsg = response.errorsList.joinToString("; ")
            logger.info("Schema validation failed for event '{}': {}", eventKey, errorMsg)
            throw ServiceException("Invalid JSON Schema (Draft 7): $errorMsg", HttpStatus.BAD_REQUEST)
        }

        logger.info("Schema validated for event type '{}'", eventKey)
    }
}
