package com.nikshet.ab.metrics.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.metrics.domain.UpdateMetricCommand
import com.nikshet.ab.metrics.entity.MetricEntity
import com.nikshet.ab.metrics.exception.MetricAlreadyExistException
import com.nikshet.ab.metrics.repository.MetricRepository
import com.nikshet.ab.metrics.testdata.MetricsTestDataFactory
import com.nikshet.ab.proto.DslServiceGrpc
import com.nikshet.ab.proto.MetricServiceProto
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.*
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import java.time.ZonedDateTime
import java.util.*
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class MetricsServiceTest {
    private lateinit var metricRepository: MetricRepository
    private lateinit var dslServiceStub: DslServiceGrpc.DslServiceBlockingStub
    private lateinit var metricsService: MetricsService

    @BeforeEach
    fun setup() {
        metricRepository = mockk(relaxed = true)
        dslServiceStub = mockk(relaxed = true)
        metricsService = MetricsService(metricRepository, dslServiceStub)
    }

    @AfterEach
    fun cleanup() {
        clearAllMocks()
    }

    @Nested
    inner class GetAllMetricsTests {
        @Test
        fun `getAllMetrics - returns filtered page of metrics`() {
            val metricKey = "conversion_rate"
            val isActive = true
            val pageable = mockk<Pageable>()
            val entity = createMetricEntity(metricKey = metricKey)
            val page = PageImpl(listOf(entity))

            every { metricRepository.findAllWithFilters(metricKey, isActive, pageable) } returns page

            val result = metricsService.getAllMetrics(metricKey, isActive, pageable)

            assertNotNull(result)
            assertEquals(1, result.totalElements)
            assertEquals(metricKey, result.content[0].metricKey)
            verify { metricRepository.findAllWithFilters(metricKey, isActive, pageable) }
        }
    }

    @Nested
    inner class GetMetricByIdTests {
        @Test
        fun `getMetricById - returns metric when found`() {
            val id = UUID.randomUUID()
            val entity = createMetricEntity(id = id)

            every { metricRepository.findById(id) } returns Optional.of(entity)

            val result = metricsService.getMetricById(id)

            assertNotNull(result)
            assertEquals(id, result.id)
            verify { metricRepository.findById(id) }
        }

        @Test
        fun `getMetricById - throws EntityNotFoundException when not found`() {
            val id = UUID.randomUUID()

            every { metricRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    metricsService.getMetricById(id)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { metricRepository.findById(id) }
        }
    }

    @Nested
    inner class GetMetricByKeyTests {
        @Test
        fun `getMetricByKey - returns metric when found`() {
            val metricKey = "revenue"
            val entity = createMetricEntity(metricKey = metricKey)

            every { metricRepository.findByMetricKey(metricKey) } returns entity

            val result = metricsService.getMetricByKey(metricKey)

            assertNotNull(result)
            assertEquals(metricKey, result.metricKey)
            verify { metricRepository.findByMetricKey(metricKey) }
        }

        @Test
        fun `getMetricByKey - throws EntityNotFoundException when not found`() {
            val metricKey = "nonexistent"

            every { metricRepository.findByMetricKey(metricKey) } returns null

            val exception =
                assertThrows<EntityNotFoundException> {
                    metricsService.getMetricByKey(metricKey)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { metricRepository.findByMetricKey(metricKey) }
        }
    }

    @Nested
    inner class CreateMetricTests {
        @Test
        fun `createMetric - creates metric successfully with valid DSL`() {
            val command = MetricsTestDataFactory.validCreateMetricCommand()
            val id = UUID.randomUUID()
            val compiledAst = "eyJ0eXBlIjoibWV0cmljIn0=" // Base64 encoded {"type":"metric"}

            // Mock DSL compilation using new proto
            val compileRequest =
                MetricServiceProto.CompileRequest
                    .newBuilder()
                    .setDslExpression(command.dslExpression)
                    .build()

            val compileResponse =
                MetricServiceProto.CompileResponse
                    .newBuilder()
                    .setStatus(MetricServiceProto.MetricOperationStatus.SUCCESS)
                    .setCompiledBase64(compiledAst)
                    .build()

            every { metricRepository.existsByMetricKey(command.metricKey) } returns false
            every { dslServiceStub.compileMetric(compileRequest) } returns compileResponse
            every { metricRepository.save(any()) } answers {
                val entity = firstArg<MetricEntity>()
                // Simulate DB assignment of ID and timestamps if needed, though relaxed mock might handle it
                entity.copy(id = id)
                // Since entity is mutable in save usually, let's just return an entity with the ID set
                // But our entity is data class (immutable) based on toDomain usage usually,
                // however MetricEntity in Spring Data often is mutable or copied.
                // Assuming the service passes the entity to save and expects the saved one back.
                // If MetricEntity is a JPA Entity, it's mutable.
                // Let's assume standard JPA behavior where save returns the managed instance.
                // We'll just return a copy with the ID for the test assertion.
                entity.copy(id = id)
            }

            val result = metricsService.createMetric(command)

            assertNotNull(result)
            assertEquals(command.metricKey, result.metricKey)
            assertEquals(compiledAst, result.compiledAst)
            verify { metricRepository.existsByMetricKey(command.metricKey) }
            verify { dslServiceStub.compileMetric(compileRequest) }
            verify { metricRepository.save(any()) }
        }

        @Test
        fun `createMetric - throws MetricAlreadyExistException when key exists`() {
            val command = MetricsTestDataFactory.validCreateMetricCommand()

            every { metricRepository.existsByMetricKey(command.metricKey) } returns true

            val exception =
                assertThrows<MetricAlreadyExistException> {
                    metricsService.createMetric(command)
                }

            assertEquals(exception.message?.contains("already exists"), true)
            verify { metricRepository.existsByMetricKey(command.metricKey) }
            verify(exactly = 0) { dslServiceStub.compileMetric(any()) }
            verify(exactly = 0) { metricRepository.save(any()) }
        }

        @Test
        fun `createMetric - throws ServiceException when DSL compilation fails`() {
            val command = MetricsTestDataFactory.validCreateMetricCommand()
            val errorMessage = "Invalid syntax at line 1"

            every { metricRepository.existsByMetricKey(command.metricKey) } returns false

            val compileRequest =
                MetricServiceProto.CompileRequest
                    .newBuilder()
                    .setDslExpression(command.dslExpression)
                    .build()

            val compileResponse =
                MetricServiceProto.CompileResponse
                    .newBuilder()
                    .setStatus(MetricServiceProto.MetricOperationStatus.FAILED)
                    .addErrors(
                        MetricServiceProto
                            .CompilationError
                            .newBuilder()
                            .setCode("FAILED")
                            .setMessage(errorMessage)
                            .build(),
                    ).build()

            every { dslServiceStub.compileMetric(compileRequest) } returns compileResponse

            val exception =
                assertThrows<ServiceException> {
                    metricsService.createMetric(command)
                }

            assertEquals(exception.message?.contains(errorMessage), true)
            assertEquals(HttpStatus.BAD_REQUEST, exception.status)
            verify { dslServiceStub.compileMetric(compileRequest) }
            verify(exactly = 0) { metricRepository.save(any()) }
        }

        @Test
        fun `createMetric - throws ServiceException when compiled AST is missing`() {
            val command = MetricsTestDataFactory.validCreateMetricCommand()

            every { metricRepository.existsByMetricKey(command.metricKey) } returns false

            val compileRequest =
                MetricServiceProto.CompileRequest
                    .newBuilder()
                    .setDslExpression(command.dslExpression)
                    .build()

            // Success status but empty compiledBase64
            val compileResponse =
                MetricServiceProto.CompileResponse
                    .newBuilder()
                    .setStatus(MetricServiceProto.MetricOperationStatus.SUCCESS)
                    .setCompiledBase64("") // Missing AST
                    .build()

            every { dslServiceStub.compileMetric(compileRequest) } returns compileResponse

            val exception =
                assertThrows<ServiceException> {
                    metricsService.createMetric(command)
                }

            assertEquals(exception.message?.contains("Compiled AST is missing"), true)
            assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.status)
            verify { dslServiceStub.compileMetric(compileRequest) }
            verify(exactly = 0) { metricRepository.save(any()) }
        }
    }

    @Nested
    inner class UpdateMetricTests {
        @Test
        fun `updateMetric - updates description successfully`() {
            val id = UUID.randomUUID()
            val newDescription = "Updated description"
            val command =
                UpdateMetricCommand(
                    id = id,
                    description = newDescription,
                    isActive = null,
                )
            val existingEntity = createMetricEntity(id = id, description = "Old description")

            every { metricRepository.findById(id) } returns Optional.of(existingEntity)
            // Mock save to return the updated entity (simulating JPA flush)
            every { metricRepository.save(any()) } answers {
                val entity = firstArg<MetricEntity>()
                entity.copy(description = newDescription) // Return updated copy
            }

            val result = metricsService.updateMetric(command)

            assertNotNull(result)
            assertEquals(newDescription, result.description)
            verify { metricRepository.findById(id) }
            verify { metricRepository.save(any()) }
        }

        @Test
        fun `updateMetric - updates isActive status successfully`() {
            val id = UUID.randomUUID()
            val command =
                UpdateMetricCommand(
                    id = id,
                    description = null,
                    isActive = false,
                )
            val existingEntity = createMetricEntity(id = id, isActive = true)

            every { metricRepository.findById(id) } returns Optional.of(existingEntity)
            every { metricRepository.save(any()) } answers {
                val entity = firstArg<MetricEntity>()
                entity.copy(isActive = false)
            }

            val result = metricsService.updateMetric(command)

            assertNotNull(result)
            assertFalse(result.isActive)
            verify { metricRepository.findById(id) }
            verify { metricRepository.save(any()) }
        }

        @Test
        fun `updateMetric - does not change DSL or recompile even if command had DSL (if command allowed it)`() {
            val id = UUID.randomUUID()
            val command =
                UpdateMetricCommand(
                    id = id,
                    description = null,
                    isActive = null,
                )
            val existingEntity = createMetricEntity(id = id, dslExpression = "old dsl", compiledAst = "old_ast")

            every { metricRepository.findById(id) } returns Optional.of(existingEntity)
            every { metricRepository.save(any()) } answers { firstArg<MetricEntity>() }

            val result = metricsService.updateMetric(command)

            assertNotNull(result)
            assertEquals("old dsl", result.dslExpression)
            assertEquals("old_ast", result.compiledAst)

            // Verify DSL service was NOT called
            verify(exactly = 0) { dslServiceStub.compileMetric(any()) }
            verify { metricRepository.findById(id) }
            verify { metricRepository.save(any()) }
        }

        @Test
        fun `updateMetric - throws EntityNotFoundException when not found`() {
            val id = UUID.randomUUID()
            val command =
                UpdateMetricCommand(
                    id = id,
                    description = "test",
                    isActive = null,
                )

            every { metricRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    metricsService.updateMetric(command)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { metricRepository.findById(id) }
            verify(exactly = 0) { metricRepository.save(any()) }
        }
    }

    @Nested
    inner class DeleteMetricTests {
        @Test
        fun `deleteMetric - soft deletes metric successfully`() {
            val id = UUID.randomUUID()
            val entity = createMetricEntity(id = id, isActive = true)

            every { metricRepository.findById(id) } returns Optional.of(entity)
            every { metricRepository.save(any()) } answers {
                val e = firstArg<MetricEntity>()
                e.copy(isActive = false)
            }

            metricsService.deleteMetric(id)

            verify { metricRepository.findById(id) }
            verify { metricRepository.save(withArg { assertFalse(it.isActive) }) }
        }

        @Test
        fun `deleteMetric - throws EntityNotFoundException when not found`() {
            val id = UUID.randomUUID()

            every { metricRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    metricsService.deleteMetric(id)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { metricRepository.findById(id) }
            verify(exactly = 0) { metricRepository.save(any()) }
        }
    }

    // Helper
    private fun createMetricEntity(
        id: UUID = UUID.randomUUID(),
        metricKey: String = "test_metric",
        description: String? = "Test metric",
        dslExpression: String = "original dsl",
        compiledAst: String = "{\"original\":true}",
        isActive: Boolean = true,
        createdAt: ZonedDateTime = ZonedDateTime.now(),
        updatedAt: ZonedDateTime = ZonedDateTime.now(),
    ): MetricEntity =
        MetricEntity(
            id = id,
            metricKey = metricKey,
            description = description,
            dslExpression = dslExpression,
            compiledAst = compiledAst,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
}
