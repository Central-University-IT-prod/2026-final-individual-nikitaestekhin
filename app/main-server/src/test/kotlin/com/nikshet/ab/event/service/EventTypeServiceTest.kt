package com.nikshet.ab.event.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.event.domain.UpdateEventTypeCommand
import com.nikshet.ab.event.entity.EventTypeEntity
import com.nikshet.ab.event.exception.EventTypeAlreadyExistsException
import com.nikshet.ab.event.repository.EventTypeRepository
import com.nikshet.ab.event.testdata.EventTypeTestDataFactory
import com.nikshet.ab.proto.SchemaValidationProto
import com.nikshet.ab.proto.SchemaValidationServiceGrpc
import io.grpc.StatusRuntimeException
import io.mockk.*
import org.junit.jupiter.api.*
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import java.time.ZonedDateTime
import java.util.*
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EventTypeServiceTest {
    private lateinit var eventTypeRepository: EventTypeRepository
    private lateinit var schemaValidationServiceStub: SchemaValidationServiceGrpc.SchemaValidationServiceBlockingStub
    private lateinit var eventTypeService: EventTypeService

    @BeforeEach
    fun setup() {
        eventTypeRepository = mockk(relaxed = true)
        schemaValidationServiceStub = mockk(relaxed = true)
        eventTypeService = EventTypeService(eventTypeRepository, schemaValidationServiceStub)
    }

    @AfterEach
    fun cleanup() {
        clearAllMocks()
    }

    @Nested
    inner class GetAllEventTypesTests {
        @Test
        fun `getAllEventTypes - returns filtered page of event types with isActive=true`() {
            val isActive = true
            val pageable = mockk<Pageable>()
            val entity = createEventTypeEntity(isActive = isActive)
            val page = PageImpl(listOf(entity))
            every { eventTypeRepository.findAllByIsActive(pageable, isActive) } returns page

            val result = eventTypeService.getAllEventTypes(isActive, pageable)

            assertNotNull(result)
            assertEquals(1, result.totalElements)
            assertEquals(isActive, result.content[0].isActive)
            verify { eventTypeRepository.findAllByIsActive(pageable, isActive) }
        }

        @Test
        fun `getAllEventTypes - returns filtered page of event types with isActive=false`() {
            val isActive = false
            val pageable = mockk<Pageable>()
            val entity = createEventTypeEntity(isActive = isActive)
            val page = PageImpl(listOf(entity))
            every { eventTypeRepository.findAllByIsActive(pageable, isActive) } returns page

            val result = eventTypeService.getAllEventTypes(isActive, pageable)

            assertNotNull(result)
            assertEquals(1, result.totalElements)
            assertEquals(isActive, result.content[0].isActive)
            verify { eventTypeRepository.findAllByIsActive(pageable, isActive) }
        }

        @Test
        fun `getAllEventTypes - returns all event types when isActive is null`() {
            val pageable = mockk<Pageable>()
            val entity = createEventTypeEntity()
            val page = PageImpl(listOf(entity))
            every { eventTypeRepository.findAll(pageable) } returns page

            val result = eventTypeService.getAllEventTypes(null, pageable)

            assertNotNull(result)
            assertEquals(1, result.totalElements)
            verify { eventTypeRepository.findAll(pageable) }
        }

        @Test
        fun `getAllEventTypes - returns empty page when no event types found`() {
            val pageable = mockk<Pageable>()
            val page = PageImpl<EventTypeEntity>(emptyList())
            every { eventTypeRepository.findAll(pageable) } returns page

            val result = eventTypeService.getAllEventTypes(null, pageable)

            assertNotNull(result)
            assertEquals(0, result.totalElements)
            assertTrue(result.content.isEmpty())
        }
    }

    @Nested
    inner class GetEventTypeByIdTests {
        @Test
        fun `getEventTypeById - returns event type when found`() {
            val id = UUID.randomUUID()
            val entity = createEventTypeEntity(id = id)
            every { eventTypeRepository.findById(id) } returns Optional.of(entity)

            val result = eventTypeService.getEventTypeById(id)

            assertNotNull(result)
            assertEquals(id, result.id)
            assertEquals(entity.eventKey, result.eventKey)
            verify { eventTypeRepository.findById(id) }
        }

        @Test
        fun `getEventTypeById - throws EntityNotFoundException when not found`() {
            val id = UUID.randomUUID()
            every { eventTypeRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    eventTypeService.getEventTypeById(id)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { eventTypeRepository.findById(id) }
        }
    }

    @Nested
    inner class GetEventTypeByKeyTests {
        @Test
        fun `getEventTypeByKey - returns event type when found`() {
            val eventKey = "button_clicked"
            val entity = createEventTypeEntity(eventKey = eventKey, isActive = true)
            every { eventTypeRepository.findByEventKeyAndIsActiveTrue(eventKey) } returns
                Optional.of(entity)

            val result = eventTypeService.getEventTypeByKey(eventKey)

            assertNotNull(result)
            assertEquals(eventKey, result.eventKey)
            verify { eventTypeRepository.findByEventKeyAndIsActiveTrue(eventKey) }
        }

        @Test
        fun `getEventTypeByKey - throws EntityNotFoundException when not found`() {
            val eventKey = "nonexistent"
            every { eventTypeRepository.findByEventKeyAndIsActiveTrue(eventKey) } returns
                Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    eventTypeService.getEventTypeByKey(eventKey)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { eventTypeRepository.findByEventKeyAndIsActiveTrue(eventKey) }
        }

        @Test
        fun `getEventTypeByKey - throws EntityNotFoundException when event type is inactive`() {
            val eventKey = "archived_event"
            every { eventTypeRepository.findByEventKeyAndIsActiveTrue(eventKey) } returns
                Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    eventTypeService.getEventTypeByKey(eventKey)
                }

            assertEquals(exception.message?.contains("Active event type"), true)
        }
    }

    @Nested
    inner class CreateEventTypeTests {
        @Test
        fun `createEventType - creates event type successfully with valid schema`() {
            val command = EventTypeTestDataFactory.validCreateEventTypeCommand()
            val id = UUID.randomUUID()
            val entitySlot = slot<EventTypeEntity>()

            every { eventTypeRepository.existsByEventKey(command.eventKey) } returns false
            every { schemaValidationServiceStub.validateSchema(any()) } returns
                SchemaValidationProto.ValidateSchemaResponse
                    .newBuilder()
                    .setIsValid(true)
                    .build()
            every { eventTypeRepository.save(capture(entitySlot)) } answers {
                entitySlot.captured.apply { this.id = id }
            }

            val result = eventTypeService.createEventType(command)

            assertNotNull(result)
            assertEquals(command.eventKey, result.eventKey)
            assertEquals(command.name, result.name)
            assertTrue(result.isActive)
            verify { eventTypeRepository.existsByEventKey(command.eventKey) }
            verify { schemaValidationServiceStub.validateSchema(any()) }
            verify { eventTypeRepository.save(any()) }
        }

        @Test
        fun `createEventType - throws EventTypeAlreadyExistsException when key exists`() {
            val command = EventTypeTestDataFactory.validCreateEventTypeCommand()
            every { eventTypeRepository.existsByEventKey(command.eventKey) } returns true

            val exception =
                assertThrows<EventTypeAlreadyExistsException> {
                    eventTypeService.createEventType(command)
                }

            assertEquals(exception.message?.contains("already exists"), true)
            verify { eventTypeRepository.existsByEventKey(command.eventKey) }
            verify(exactly = 0) { schemaValidationServiceStub.validateSchema(any()) }
            verify(exactly = 0) { eventTypeRepository.save(any()) }
        }

        @Test
        fun `createEventType - throws ServiceException when schema validation fails`() {
            val command = EventTypeTestDataFactory.validCreateEventTypeCommand()
            every { eventTypeRepository.existsByEventKey(command.eventKey) } returns false
            every { schemaValidationServiceStub.validateSchema(any()) } returns
                SchemaValidationProto.ValidateSchemaResponse
                    .newBuilder()
                    .setIsValid(false)
                    .addErrors("Invalid schema structure")
                    .build()

            val exception =
                assertThrows<ServiceException> {
                    eventTypeService.createEventType(command)
                }

            assertEquals(exception.message?.contains("Invalid JSON Schema"), true)
            assertEquals(HttpStatus.BAD_REQUEST, exception.status)
            verify { schemaValidationServiceStub.validateSchema(any()) }
            verify(exactly = 0) { eventTypeRepository.save(any()) }
        }

        @Test
        fun `createEventType - throws ServiceException on gRPC error`() {
            val command = EventTypeTestDataFactory.validCreateEventTypeCommand()
            every { eventTypeRepository.existsByEventKey(command.eventKey) } returns false
            every { schemaValidationServiceStub.validateSchema(any()) } throws
                StatusRuntimeException(io.grpc.Status.UNAVAILABLE)

            val exception =
                assertThrows<ServiceException> {
                    eventTypeService.createEventType(command)
                }

            assertEquals(exception.message?.contains("unavailable"), true)
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.status)
            verify(exactly = 0) { eventTypeRepository.save(any()) }
        }

        @Test
        fun `createEventType - sets isActive to true by default`() {
            val command = EventTypeTestDataFactory.validCreateEventTypeCommand()
            val id = UUID.randomUUID()
            val entitySlot = slot<EventTypeEntity>()

            every { eventTypeRepository.existsByEventKey(command.eventKey) } returns false
            every { schemaValidationServiceStub.validateSchema(any()) } returns
                SchemaValidationProto.ValidateSchemaResponse
                    .newBuilder()
                    .setIsValid(true)
                    .build()
            every { eventTypeRepository.save(capture(entitySlot)) } answers {
                entitySlot.captured.apply { this.id = id }
            }

            eventTypeService.createEventType(command)

            assertTrue(entitySlot.captured.isActive)
        }
    }

    @Nested
    inner class UpdateEventTypeTests {
        @Test
        fun `updateEventType - updates name and description successfully`() {
            val id = UUID.randomUUID()
            val command =
                UpdateEventTypeCommand(
                    id = id,
                    name = "Updated Name",
                    description = "Updated description",
                    validationSchema = null,
                    isActive = null,
                )
            val existingEntity = createEventTypeEntity(id = id)
            every { eventTypeRepository.findById(id) } returns Optional.of(existingEntity)
            every { eventTypeRepository.save(any()) } returns existingEntity

            val result = eventTypeService.updateEventType(command)

            assertNotNull(result)
            assertEquals("Updated Name", result.name)
            assertEquals("Updated description", result.description)
            verify { eventTypeRepository.findById(id) }
            verify { eventTypeRepository.save(any()) }
        }

        @Test
        fun `updateEventType - validates new schema when provided`() {
            val id = UUID.randomUUID()
            val newSchema = EventTypeTestDataFactory.createValidSchemaMap()
            val command =
                UpdateEventTypeCommand(
                    id = id,
                    name = null,
                    description = null,
                    validationSchema = newSchema,
                    isActive = null,
                )
            val existingEntity = createEventTypeEntity(id = id)
            every { eventTypeRepository.findById(id) } returns Optional.of(existingEntity)
            every { schemaValidationServiceStub.validateSchema(any()) } returns
                SchemaValidationProto.ValidateSchemaResponse
                    .newBuilder()
                    .setIsValid(true)
                    .build()
            every { eventTypeRepository.save(any()) } returns existingEntity

            val result = eventTypeService.updateEventType(command)

            assertNotNull(result)
            verify { schemaValidationServiceStub.validateSchema(any()) }
            verify { eventTypeRepository.save(any()) }
        }

        @Test
        fun `updateEventType - updates isActive status`() {
            val id = UUID.randomUUID()
            val command =
                UpdateEventTypeCommand(
                    id = id,
                    name = null,
                    description = null,
                    validationSchema = null,
                    isActive = false,
                )
            val existingEntity = createEventTypeEntity(id = id, isActive = true)
            every { eventTypeRepository.findById(id) } returns Optional.of(existingEntity)
            every { eventTypeRepository.save(any()) } returns existingEntity

            val result = eventTypeService.updateEventType(command)

            assertNotNull(result)
            assertFalse(result.isActive)
            verify { eventTypeRepository.save(any()) }
        }

        @Test
        fun `updateEventType - throws EntityNotFoundException when not found`() {
            val id = UUID.randomUUID()
            val command =
                UpdateEventTypeCommand(
                    id = id,
                    name = "test",
                    description = null,
                    validationSchema = null,
                    isActive = null,
                )
            every { eventTypeRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    eventTypeService.updateEventType(command)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { eventTypeRepository.findById(id) }
            verify(exactly = 0) { eventTypeRepository.save(any()) }
        }

        @Test
        fun `updateEventType - throws ServiceException when new schema is invalid`() {
            val id = UUID.randomUUID()
            val newSchema = EventTypeTestDataFactory.createInvalidSchemaMap()
            val command =
                UpdateEventTypeCommand(
                    id = id,
                    name = null,
                    description = null,
                    validationSchema = newSchema,
                    isActive = null,
                )
            val existingEntity = createEventTypeEntity(id = id)
            every { eventTypeRepository.findById(id) } returns Optional.of(existingEntity)
            every { schemaValidationServiceStub.validateSchema(any()) } returns
                SchemaValidationProto.ValidateSchemaResponse
                    .newBuilder()
                    .setIsValid(false)
                    .addErrors("Invalid schema")
                    .build()

            val exception =
                assertThrows<ServiceException> {
                    eventTypeService.updateEventType(command)
                }

            assertEquals(exception.message?.contains("Invalid JSON Schema"), true)
            verify(exactly = 0) { eventTypeRepository.save(any()) }
        }

        @Test
        fun `updateEventType - does not validate schema when schema is not provided`() {
            val id = UUID.randomUUID()
            val command =
                UpdateEventTypeCommand(
                    id = id,
                    name = "Updated Name",
                    description = null,
                    validationSchema = null,
                    isActive = null,
                )
            val existingEntity = createEventTypeEntity(id = id)
            every { eventTypeRepository.findById(id) } returns Optional.of(existingEntity)
            every { eventTypeRepository.save(any()) } returns existingEntity

            eventTypeService.updateEventType(command)

            verify(exactly = 0) { schemaValidationServiceStub.validateSchema(any()) }
        }

        @Test
        fun `updateEventType - updates only provided fields`() {
            val id = UUID.randomUUID()
            val command =
                UpdateEventTypeCommand(
                    id = id,
                    name = "New Name",
                    description = null,
                    validationSchema = null,
                    isActive = null,
                )
            val existingEntity = createEventTypeEntity(id = id, name = "Old Name", description = "Old desc")
            every { eventTypeRepository.findById(id) } returns Optional.of(existingEntity)
            every { eventTypeRepository.save(any()) } returns existingEntity

            val result = eventTypeService.updateEventType(command)

            assertNotNull(result)
            assertEquals("New Name", result.name)
            assertEquals("Old desc", result.description)
        }
    }

    @Nested
    inner class ArchiveEventTypeTests {
        @Test
        fun `archiveEventType - soft deletes event type successfully`() {
            val id = UUID.randomUUID()
            val entity = createEventTypeEntity(id = id, isActive = true)
            every { eventTypeRepository.findById(id) } returns Optional.of(entity)
            every { eventTypeRepository.save(any()) } returns entity

            eventTypeService.archiveEventType(id)

            assertFalse(entity.isActive)
            verify { eventTypeRepository.findById(id) }
            verify { eventTypeRepository.save(entity) }
        }

        @Test
        fun `archiveEventType - throws EntityNotFoundException when not found`() {
            val id = UUID.randomUUID()
            every { eventTypeRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    eventTypeService.archiveEventType(id)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { eventTypeRepository.findById(id) }
            verify(exactly = 0) { eventTypeRepository.save(any()) }
        }
    }

    private fun createEventTypeEntity(
        id: UUID = UUID.randomUUID(),
        eventKey: String = "test_event",
        name: String = "Test Event Type",
        description: String? = "Test description",
        validationSchema: Map<String, Any> = EventTypeTestDataFactory.createValidSchemaMap(),
        isActive: Boolean = true,
    ): EventTypeEntity =
        EventTypeEntity(
            id = id,
            eventKey = eventKey,
            name = name,
            description = description,
            validationSchema = validationSchema,
            isActive = isActive,
            createdAt = ZonedDateTime.now(),
            updatedAt = ZonedDateTime.now(),
        )
}
