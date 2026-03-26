package com.nikshet.ab.event.controller

import com.nikshet.ab.auth.component.UserArgumentResolver
import com.nikshet.ab.auth.component.UserIdArgumentResolver
import com.nikshet.ab.auth.config.TestSecurityConfig
import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.event.exception.EventTypeAlreadyExistsException
import com.nikshet.ab.event.service.EventTypeService
import com.nikshet.ab.event.testconfig.EventTypeTestConfig
import com.nikshet.ab.event.testdata.EventTypeTestDataFactory
import com.nikshet.ab.security.component.JwtAuthenticationFilter
import com.nikshet.ab.testutil.TestExtensions.objectMapper
import com.nikshet.ab.testutil.clearAuth
import com.nikshet.ab.testutil.withAuth
import com.nikshet.ab.user.domain.UserData
import com.nikshet.ab.user.entity.UserRole
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.FilterType
import org.springframework.context.annotation.Import
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import java.util.*

@WebMvcTest(
    controllers = [EventTypeController::class],
    excludeFilters = [
        ComponentScan.Filter(
            type = FilterType.ASSIGNABLE_TYPE,
            classes = [JwtAuthenticationFilter::class],
        ),
    ],
)
@Import(
    TestSecurityConfig::class,
    UserArgumentResolver::class,
    UserIdArgumentResolver::class,
    EventTypeTestConfig::class,
)
class EventTypeControllerWebMvcTest(
    @Autowired val mockMvc: MockMvc,
    @Autowired val eventTypeService: EventTypeService,
) {
    private val admin = UserData(UUID.randomUUID(), "admin", "admin@test.com", listOf(UserRole.ADMIN))
    private val experimenter =
        UserData(UUID.randomUUID(), "experimenter", "exp@test.com", listOf(UserRole.EXPERIMENTER))
    private val viewer = UserData(UUID.randomUUID(), "viewer", "viewer@test.com", listOf(UserRole.VIEWER))

    @BeforeEach
    fun setup() {
        clearAuth()
    }

    @AfterEach
    fun cleanup() {
        clearAllMocks()
    }

    @Nested
    inner class GetAllEventTypesTests {
        @Test
        fun `getAllEventTypes - returns paginated event types for viewer`() {
            val eventTypeResponse = EventTypeTestDataFactory.createEventTypeDomain()
            val pageResponse = PageImpl(listOf(eventTypeResponse))
            every { eventTypeService.getAllEventTypes(any(), any<Pageable>()) } returns pageResponse

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/events") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.content").isArray
                        jsonPath("$.content[0].eventKey").value(eventTypeResponse.eventKey)
                    }
            }
            verify { eventTypeService.getAllEventTypes(null, any()) }
        }

        @Test
        fun `getAllEventTypes - returns filtered event types for admin`() {
            val eventTypeResponse = EventTypeTestDataFactory.createEventTypeDomain()
            val pageResponse = PageImpl(listOf(eventTypeResponse))
            every { eventTypeService.getAllEventTypes(true, any<Pageable>()) } returns pageResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/events") {
                        contentType = MediaType.APPLICATION_JSON
                        param("isActive", "true")
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.content").isArray
                    }
            }
            verify { eventTypeService.getAllEventTypes(true, any()) }
        }
    }

    @Nested
    inner class GetEventTypeByIdTests {
        @Test
        fun `getEventTypeById - returns event type for viewer`() {
            val id = UUID.randomUUID()
            val entity = EventTypeTestDataFactory.createEventTypeDomain(id = id)

            every { eventTypeService.getEventTypeById(id) } returns entity

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(id.toString())
                    }
            }
            verify { eventTypeService.getEventTypeById(id) }
        }

        @Test
        fun `getEventTypeById - returns 404 when not found`() {
            val id = UUID.randomUUID()

            every { eventTypeService.getEventTypeById(id) } throws
                EntityNotFoundException("Event type with id '$id' not found")

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }
            verify { eventTypeService.getEventTypeById(id) }
        }
    }

    @Nested
    inner class GetEventTypeByKeyTests {
        @Test
        fun `getEventTypeByKey - returns event type for viewer`() {
            val eventKey = "button_clicked"
            every { eventTypeService.getEventTypeByKey(eventKey) } returns
                EventTypeTestDataFactory.createEventTypeDomain(eventKey = eventKey)

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/events/key/$eventKey") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.eventKey").value(eventKey)
                    }
            }
            verify { eventTypeService.getEventTypeByKey(eventKey) }
        }

        @Test
        fun `getEventTypeByKey - returns 404 when not found`() {
            val eventKey = "nonexistent_key"
            every { eventTypeService.getEventTypeByKey(eventKey) } throws
                EntityNotFoundException("Not found")

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/events/key/$eventKey") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }
            verify { eventTypeService.getEventTypeByKey(eventKey) }
        }
    }

    @Nested
    inner class CreateEventTypeTests {
        @Test
        fun `createEventType - valid request returns 201 for admin`() {
            val request = EventTypeTestDataFactory.validEventTypeCreateRequest()
            val eventTypeResponse =
                EventTypeTestDataFactory.createEventTypeDomain(
                    eventKey = request.eventKey,
                    validationSchema = request.validationSchema,
                )
            every { eventTypeService.createEventType(any()) } returns eventTypeResponse

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/events") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                        jsonPath("$.eventKey").value(request.eventKey)
                        jsonPath("$.name").value(request.name)
                    }
            }
            verify { eventTypeService.createEventType(any()) }
        }

        @Test
        fun `createEventType - valid request returns 201 for experimenter`() {
            val request = EventTypeTestDataFactory.validEventTypeCreateRequest()
            val eventTypeResponse = EventTypeTestDataFactory.createEventTypeDomain()
            every { eventTypeService.createEventType(any()) } returns eventTypeResponse

            withAuth(experimenter) {
                mockMvc
                    .post("/api/v1/events") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                    }
            }
            verify { eventTypeService.createEventType(any()) }
        }

        @Test
        fun `createEventType - returns 409 when event key exists`() {
            val request = EventTypeTestDataFactory.validEventTypeCreateRequest()
            every { eventTypeService.createEventType(any()) } throws
                EventTypeAlreadyExistsException("Already exists")

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/events") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isConflict() }
                    }
            }
            verify { eventTypeService.createEventType(any()) }
        }

        @Test
        fun `createEventType - returns 400 when schema is invalid`() {
            val request = EventTypeTestDataFactory.validEventTypeCreateRequest()
            every { eventTypeService.createEventType(any()) } throws
                ServiceException(
                    "Invalid JSON Schema",
                    HttpStatus.BAD_REQUEST,
                )

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/events") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isBadRequest() }
                    }
            }
            verify { eventTypeService.createEventType(any()) }
        }

        @Test
        fun `createEventType - returns 403 for viewer`() {
            val request = EventTypeTestDataFactory.validEventTypeCreateRequest()

            withAuth(viewer) {
                mockMvc
                    .post("/api/v1/events") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Nested
    inner class UpdateEventTypeTests {
        @Test
        fun `updateEventType - valid request returns 200 for admin`() {
            val id = UUID.randomUUID()
            val request = EventTypeTestDataFactory.validEventTypeUpdateRequest()
            val eventTypeResponse = EventTypeTestDataFactory.createEventTypeDomain(id = id)
            every { eventTypeService.updateEventType(any()) } returns eventTypeResponse

            withAuth(admin) {
                mockMvc
                    .put("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(id.toString())
                    }
            }
            verify { eventTypeService.updateEventType(any()) }
        }

        @Test
        fun `updateEventType - valid request returns 200 for experimenter`() {
            val id = UUID.randomUUID()
            val request = EventTypeTestDataFactory.validEventTypeUpdateRequest()
            val eventTypeResponse = EventTypeTestDataFactory.createEventTypeDomain(id = id)
            every { eventTypeService.updateEventType(any()) } returns eventTypeResponse

            withAuth(experimenter) {
                mockMvc
                    .put("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isOk() }
                    }
            }
            verify { eventTypeService.updateEventType(any()) }
        }

        @Test
        fun `updateEventType - returns 404 when event type not found`() {
            val id = UUID.randomUUID()
            val request = EventTypeTestDataFactory.validEventTypeUpdateRequest()
            every { eventTypeService.updateEventType(any()) } throws
                EntityNotFoundException("Not found")

            withAuth(admin) {
                mockMvc
                    .put("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isNotFound() }
                    }
            }
            verify { eventTypeService.updateEventType(any()) }
        }

        @Test
        fun `updateEventType - returns 403 for viewer`() {
            val id = UUID.randomUUID()
            val request = EventTypeTestDataFactory.validEventTypeUpdateRequest()

            withAuth(viewer) {
                mockMvc
                    .put("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Nested
    inner class ArchiveEventTypeTests {
        @Test
        fun `archiveEventType - returns 204 for admin`() {
            val id = UUID.randomUUID()
            every { eventTypeService.archiveEventType(id) } returns Unit

            withAuth(admin) {
                mockMvc
                    .delete("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNoContent() }
                    }
            }
            verify { eventTypeService.archiveEventType(id) }
        }

        @Test
        fun `archiveEventType - returns 404 when not found`() {
            val id = UUID.randomUUID()
            every { eventTypeService.archiveEventType(id) } throws
                EntityNotFoundException("Not found")

            withAuth(admin) {
                mockMvc
                    .delete("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }
            verify { eventTypeService.archiveEventType(id) }
        }

        @Test
        fun `archiveEventType - returns 403 for viewer`() {
            val id = UUID.randomUUID()

            withAuth(viewer) {
                mockMvc
                    .delete("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }

        @Test
        fun `archiveEventType - returns 403 for experimenter`() {
            val id = UUID.randomUUID()

            withAuth(experimenter) {
                mockMvc
                    .delete("/api/v1/events/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }
}
