package com.nikshet.ab.metrics.controller

import com.nikshet.ab.auth.component.UserArgumentResolver
import com.nikshet.ab.auth.component.UserIdArgumentResolver
import com.nikshet.ab.auth.config.TestSecurityConfig
import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.metrics.exception.MetricAlreadyExistException
import com.nikshet.ab.metrics.service.MetricsService
import com.nikshet.ab.metrics.testconfig.MetricTestConfig
import com.nikshet.ab.metrics.testdata.MetricsTestDataFactory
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
    controllers = [MetricsController::class],
    excludeFilters = [
        ComponentScan.Filter(
            type = FilterType.ASSIGNABLE_TYPE,
            classes = [
                com.nikshet.ab.security.component.JwtAuthenticationFilter::class,
            ],
        ),
    ],
)
@Import(TestSecurityConfig::class, UserArgumentResolver::class, UserIdArgumentResolver::class, MetricTestConfig::class)
class MetricsControllerWebMvcTest(
    @Autowired val mockMvc: MockMvc,
    @Autowired val metricsService: MetricsService,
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
    inner class GetAllMetricsTests {
        @Test
        fun `getAllMetrics - returns paginated metrics for viewer`() {
            val metricResponse = MetricsTestDataFactory.createMetricDomain()
            val pageResponse = PageImpl(listOf(metricResponse))

            every { metricsService.getAllMetrics(any(), any(), any<Pageable>()) } returns pageResponse

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/metrics") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.content").isArray
                        jsonPath("$.content[0].metricKey").value(metricResponse.metricKey)
                    }
            }

            verify { metricsService.getAllMetrics(null, null, any()) }
        }
    }

    @Nested
    inner class GetMetricByIdTests {
        @Test
        fun `getMetricById - returns metric for viewer`() {
            val id = UUID.randomUUID()

            every { metricsService.getMetricById(id) } returns MetricsTestDataFactory.createMetricDomain(id = id)

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/metrics/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(id.toString())
                    }
            }

            verify { metricsService.getMetricById(id) }
        }

        @Test
        fun `getMetricById - returns 404 when not found`() {
            val id = UUID.randomUUID()

            every { metricsService.getMetricById(id) } throws EntityNotFoundException("Not found")

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/metrics/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { metricsService.getMetricById(id) }
        }
    }

    @Nested
    inner class CreateMetricTests {
        @Test
        fun `createMetric - valid request returns 201 for admin`() {
            val request = MetricsTestDataFactory.validMetricCreateRequest()
            val metricResponse =
                MetricsTestDataFactory.createMetricDomain(
                    metricKey = request.metricKey,
                    dslExpression = request.dslExpression,
                )

            every { metricsService.createMetric(any()) } returns metricResponse

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/metrics") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                        jsonPath("$.metricKey").value(request.metricKey)
                        jsonPath("$.dslExpression").value(request.dslExpression)
                    }
            }

            verify { metricsService.createMetric(any()) }
        }

        @Test
        fun `createMetric - valid request returns 201 for experimenter`() {
            val request = MetricsTestDataFactory.validMetricCreateRequest()
            val metricResponse = MetricsTestDataFactory.createMetricDomain()

            every { metricsService.createMetric(any()) } returns metricResponse

            withAuth(experimenter) {
                mockMvc
                    .post("/api/v1/metrics") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                    }
            }

            verify { metricsService.createMetric(any()) }
        }

        @Test
        fun `createMetric - returns 409 when metric key exists`() {
            val request = MetricsTestDataFactory.validMetricCreateRequest()

            every { metricsService.createMetric(any()) } throws MetricAlreadyExistException("Already exists")

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/metrics") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isConflict() }
                    }
            }

            verify { metricsService.createMetric(any()) }
        }

        @Test
        fun `createMetric - returns 400 when DSL is invalid`() {
            val request = MetricsTestDataFactory.validMetricCreateRequest()

            every { metricsService.createMetric(any()) } throws
                ServiceException(
                    "Invalid DSL",
                    HttpStatus.BAD_REQUEST,
                )

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/metrics") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isBadRequest() }
                    }
            }

            verify { metricsService.createMetric(any()) }
        }

        @Test
        fun `createMetric - returns 403 for viewer`() {
            val request = MetricsTestDataFactory.validMetricCreateRequest()

            withAuth(viewer) {
                mockMvc
                    .post("/api/v1/metrics") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Nested
    inner class UpdateMetricTests {
        @Test
        fun `updateMetric - valid request returns 200 for admin`() {
            val id = UUID.randomUUID()
            val request = MetricsTestDataFactory.validMetricUpdateRequest()
            val metricResponse = MetricsTestDataFactory.createMetricDomain(id = id)

            every { metricsService.updateMetric(any()) } returns metricResponse

            withAuth(admin) {
                mockMvc
                    .put("/api/v1/metrics/$id") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(id.toString())
                    }
            }

            verify { metricsService.updateMetric(any()) }
        }

        @Test
        fun `updateMetric - returns 404 when metric not found`() {
            val id = UUID.randomUUID()
            val request = MetricsTestDataFactory.validMetricUpdateRequest()

            every { metricsService.updateMetric(any()) } throws EntityNotFoundException("Not found")

            withAuth(admin) {
                mockMvc
                    .put("/api/v1/metrics/$id") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { metricsService.updateMetric(any()) }
        }

        @Test
        fun `updateMetric - returns 403 for viewer`() {
            val id = UUID.randomUUID()
            val request = MetricsTestDataFactory.validMetricUpdateRequest()

            withAuth(viewer) {
                mockMvc
                    .put("/api/v1/metrics/$id") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Nested
    inner class DeleteMetricTests {
        @Test
        fun `deleteMetric - returns 204 for admin`() {
            val id = UUID.randomUUID()

            every { metricsService.deleteMetric(id) } returns Unit

            withAuth(admin) {
                mockMvc
                    .delete("/api/v1/metrics/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNoContent() }
                    }
            }

            verify { metricsService.deleteMetric(id) }
        }

        @Test
        fun `deleteMetric - returns 404 when not found`() {
            val id = UUID.randomUUID()

            every { metricsService.deleteMetric(id) } throws EntityNotFoundException("Not found")

            withAuth(admin) {
                mockMvc
                    .delete("/api/v1/metrics/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { metricsService.deleteMetric(id) }
        }

        @Test
        fun `deleteMetric - returns 403 for viewer`() {
            val id = UUID.randomUUID()

            withAuth(viewer) {
                mockMvc
                    .delete("/api/v1/metrics/$id") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }
}
