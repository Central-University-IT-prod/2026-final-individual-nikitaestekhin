package com.nikshet.ab.feature.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.feature.domain.FeatureFlagType
import com.nikshet.ab.feature.dto.common.FeatureTypeMetadataDto
import com.nikshet.ab.feature.dto.request.FeatureBulkCreateRequest
import com.nikshet.ab.feature.dto.request.FeatureCreateRequest
import com.nikshet.ab.feature.dto.request.FeatureUpdateRequest
import com.nikshet.ab.feature.dto.response.BulkCreateItemResult
import com.nikshet.ab.feature.entity.FeatureEntity
import com.nikshet.ab.feature.entity.FeatureTagEntity
import com.nikshet.ab.feature.repository.FeatureRepository
import com.nikshet.ab.feature.repository.FeatureTagRepository
import com.nikshet.ab.feature.testdata.FeatureTestDataFactory
import io.mockk.*
import org.junit.jupiter.api.*
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.data.repository.findByIdOrNull
import java.time.ZonedDateTime
import java.util.*
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FeatureServiceTest {
    private lateinit var featureRepository: FeatureRepository
    private lateinit var featureTagRepository: FeatureTagRepository
    private lateinit var featureService: FeatureService

    @BeforeEach
    fun setup() {
        featureRepository = mockk(relaxed = true)
        featureTagRepository = mockk(relaxed = true)
        featureService = FeatureService(featureRepository, featureTagRepository)
    }

    @AfterEach
    fun cleanup() {
        clearAllMocks()
    }

    @Nested
    inner class GetAllFeaturesTests {
        @Test
        fun `getAllFeatures - returns filtered page of features`() {
            val featureKey = "button_color"
            val featureType = FeatureFlagType.STRING
            val isActive = true
            val tagName = "ui"
            val pageable = mockk<Pageable>()
            val entity = createFeatureEntity(featureKey = featureKey)
            val page = PageImpl(listOf(entity))

            every {
                featureRepository.findAllWithFilters(
                    featureKey,
                    featureType,
                    isActive,
                    tagName,
                    pageable,
                )
            } returns page

            val result = featureService.getAllFeatures(featureKey, featureType, isActive, tagName, pageable)

            assertNotNull(result)
            assertEquals(1, result.totalElements)
            assertEquals(featureKey, result.content[0].featureKey)
            verify { featureRepository.findAllWithFilters(featureKey, featureType, isActive, tagName, pageable) }
        }
    }

    @Nested
    inner class GetFeatureByIdTests {
        @Test
        fun `getFeatureById - returns feature when found`() {
            val id = UUID.randomUUID()
            val entity = createFeatureEntity(id = id)

            every { featureRepository.findById(id) } returns Optional.of(entity)

            val result = featureService.getFeatureById(id)

            assertNotNull(result)
            assertEquals(id, result.id)
            verify { featureRepository.findById(id) }
        }

        @Test
        fun `getFeatureById - throws EntityNotFoundException when not found`() {
            val id = UUID.randomUUID()

            every { featureRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    featureService.getFeatureById(id)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { featureRepository.findById(id) }
        }
    }

    @Nested
    inner class GetFeatureByKeyTests {
        @Test
        fun `getFeatureByKey - returns feature when found`() {
            val featureKey = "button_color"
            val entity = createFeatureEntity(featureKey = featureKey)

            every { featureRepository.findByFeatureKey(featureKey) } returns entity

            val result = featureService.getFeatureByKey(featureKey)

            assertNotNull(result)
            assertEquals(featureKey, result.featureKey)
            verify { featureRepository.findByFeatureKey(featureKey) }
        }

        @Test
        fun `getFeatureByKey - throws EntityNotFoundException when not found`() {
            val featureKey = "nonexistent"

            every { featureRepository.findByFeatureKey(featureKey) } returns null

            val exception =
                assertThrows<EntityNotFoundException> {
                    featureService.getFeatureByKey(featureKey)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { featureRepository.findByFeatureKey(featureKey) }
        }
    }

    @Nested
    inner class CreateFeatureTests {
        @Test
        fun `createFeature - creates and returns new feature`() {
            // Use valid inputs that pass real validation
            val request =
                FeatureCreateRequest(
                    featureKey = "new_flag",
                    featureType = FeatureFlagType.STRING,
                    featureTypeMetadata = FeatureTypeMetadataDto(),
                    defaultValue = "valid_default", // ✅ non-blank → passes STRING validation
                    description = "Test flag",
                    tags = null,
                )
            val id = UUID.randomUUID()
            val entitySlot = slot<FeatureEntity>()

            every { featureRepository.existsByFeatureKey(request.featureKey) } returns false
            every { featureTagRepository.findByTagName(any()) } returns null
            every { featureRepository.save(capture(entitySlot)) } answers {
                entitySlot.captured.apply { this.id = id }
            }

            val result = featureService.createFeature(request)

            assertNotNull(result)
            assertEquals(request.featureKey, result.featureKey)
            assertEquals(request.defaultValue, result.defaultValue)
            verify { featureRepository.existsByFeatureKey(request.featureKey) }
            verify { featureRepository.save(any()) }
        }

        @Test
        fun `createFeature - throws IllegalArgumentException when feature key already exists`() {
            val request = FeatureTestDataFactory.validFeatureCreateRequest()

            every { featureRepository.existsByFeatureKey(request.featureKey) } returns true

            val exception =
                assertThrows<ServiceException> {
                    featureService.createFeature(request)
                }

            assertEquals(exception.message?.contains("already exists"), true)
            verify { featureRepository.existsByFeatureKey(request.featureKey) }
            verify(exactly = 0) { featureRepository.save(any()) }
        }

        @Test
        fun `createFeature - throws IllegalArgumentException on invalid default value`() {
            // Use INVALID input to trigger real validation failure
            val request =
                FeatureCreateRequest(
                    featureKey = "bad_flag",
                    featureType = FeatureFlagType.BOOLEAN,
                    featureTypeMetadata = FeatureTypeMetadataDto(),
                    defaultValue = "maybe", // ❌ not "true"/"false" → fails BOOLEAN validation
                    description = null,
                    tags = null,
                )

            every { featureRepository.existsByFeatureKey(request.featureKey) } returns false
            // Do NOT mock validateValue — let real logic run and return false

            val exception =
                assertThrows<ServiceException> {
                    featureService.createFeature(request)
                }

            assertEquals(exception.message?.contains("Invalid default value"), true)
            verify { featureRepository.existsByFeatureKey(request.featureKey) }
            verify(exactly = 0) { featureRepository.save(any()) }
        }
    }

    @Nested
    inner class BulkCreateFeaturesTests {
        @Test
        fun `bulkCreateFeatures - creates multiple features successfully`() {
            val requests =
                listOf(
                    FeatureCreateRequest(
                        featureKey = "flag1",
                        featureType = FeatureFlagType.STRING,
                        featureTypeMetadata = FeatureTypeMetadataDto(),
                        defaultValue = "hello", // ✅ valid STRING
                        tags = null,
                    ),
                    FeatureCreateRequest(
                        featureKey = "flag2",
                        featureType = FeatureFlagType.BOOLEAN,
                        featureTypeMetadata = FeatureTypeMetadataDto(),
                        defaultValue = "false", // ✅ valid BOOLEAN
                        tags = null,
                    ),
                )
            val request = FeatureBulkCreateRequest(features = requests)

            every { featureRepository.existsByFeatureKey("flag1") } returns false
            every { featureRepository.existsByFeatureKey("flag2") } returns false
            every { featureTagRepository.findAllByTagNameIn(any()) } returns emptyList()
            every { featureRepository.save(any()) } answers {
                val entity = arg<FeatureEntity>(0)
                entity.id = UUID.randomUUID()
                entity
            }

            val result = featureService.bulkCreateFeatures(request)

            assertEquals(2, result.results.size)
            assertTrue(result.results.all { it is BulkCreateItemResult.Success })
            verify(exactly = 2) { featureRepository.save(any()) }
        }

        @Test
        fun `bulkCreateFeatures - handles duplicate feature key error`() {
            val requests =
                listOf(
                    FeatureTestDataFactory.validFeatureCreateRequest("duplicate_flag"),
                    FeatureTestDataFactory.validFeatureCreateRequest("duplicate_flag"),
                )
            val request = FeatureBulkCreateRequest(features = requests)

            every { featureRepository.existsByFeatureKey("duplicate_flag") } returns false andThen true
            every { featureTagRepository.findAllByTagNameIn(any()) } returns
                listOf(
                    FeatureTagEntity(
                        UUID.randomUUID(),
                        tagName = "tag1",
                        description = "",
                        createdAt = ZonedDateTime.now(),
                    ),
                    FeatureTagEntity(
                        UUID.randomUUID(),
                        tagName = "tag2",
                        description = "",
                        createdAt = ZonedDateTime.now(),
                    ),
                )
            every { featureRepository.save(any()) } answers {
                val entity = arg<FeatureEntity>(0)
                entity.id = UUID.randomUUID()
                entity
            }

            val result = featureService.bulkCreateFeatures(request)

            assertEquals(2, result.results.size)
            println(result.results)
            assertTrue(result.results[0] is BulkCreateItemResult.Success)
            assertTrue(result.results[1] is BulkCreateItemResult.Error)
            val error = result.results[1] as BulkCreateItemResult.Error
            assertEquals("DUPLICATE_FEATURE_KEY", error.errorCode)
            verify(exactly = 1) { featureRepository.save(any()) }
        }

        @Test
        fun `bulkCreateFeatures - handles tag not found error`() {
            val requests =
                listOf(
                    FeatureCreateRequest(
                        featureKey = "flag_with_missing_tag",
                        featureType = FeatureFlagType.STRING,
                        featureTypeMetadata = FeatureTypeMetadataDto(),
                        defaultValue = "test",
                        tags = listOf("missing_tag"),
                    ),
                )
            val request = FeatureBulkCreateRequest(features = requests)

            every { featureRepository.existsByFeatureKey("flag_with_missing_tag") } returns false
            every { featureTagRepository.findAllByTagNameIn(listOf("missing_tag")) } returns emptyList()

            val result = featureService.bulkCreateFeatures(request)

            assertEquals(1, result.results.size)
            assertTrue(result.results[0] is BulkCreateItemResult.Error)
            val error = result.results[0] as BulkCreateItemResult.Error
            assertEquals("TAG_NOT_FOUND", error.errorCode)
            verify(exactly = 0) { featureRepository.save(any()) }
        }
    }

    @Nested
    inner class UpdateFeatureTests {
        @Test
        fun `updateFeature - updates description and default value`() {
            val id = UUID.randomUUID()
            // Use valid new default value
            val request =
                FeatureUpdateRequest(
                    description = "Updated desc",
                    defaultValue = "new_valid_value", // ✅ valid for STRING type
                    isActive = null,
                    tags = null,
                )
            val existingEntity = createFeatureEntity(id = id, featureType = FeatureFlagType.STRING)

            every { featureRepository.findById(id) } returns Optional.of(existingEntity)
            every { featureTagRepository.findByTagName(any()) } returns null
            every { featureRepository.save(any()) } returns existingEntity

            val result = featureService.updateFeature(id, request)

            assertNotNull(result)
            assertEquals(request.description, result.description)
            assertEquals(request.defaultValue, result.defaultValue)
            verify { featureRepository.findById(id) }
            verify { featureRepository.save(any()) }
        }

        @Test
        fun `updateFeature - throws EntityNotFoundException when feature not found`() {
            val id = UUID.randomUUID()
            val request = FeatureTestDataFactory.validFeatureUpdateRequest()

            every { featureRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    featureService.updateFeature(id, request)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { featureRepository.findById(id) }
            verify(exactly = 0) { featureRepository.save(any()) }
        }

        @Test
        fun `updateFeature - throws IllegalArgumentException on invalid default value`() {
            val id = UUID.randomUUID()
            val request =
                FeatureUpdateRequest(
                    defaultValue = "invalid_for_boolean", // ❌
                    description = null,
                    isActive = null,
                    tags = null,
                )
            val existingEntity = createFeatureEntity(id = id, featureType = FeatureFlagType.BOOLEAN)

            every { featureRepository.findById(id) } returns Optional.of(existingEntity)
            // Let real validation fail

            val exception =
                assertThrows<ServiceException> {
                    featureService.updateFeature(id, request)
                }

            assertEquals(exception.message?.contains("Invalid default value"), true)
            verify { featureRepository.findById(id) }
            verify(exactly = 0) { featureRepository.save(any()) }
        }
    }

    @Nested
    inner class DeleteFeatureTests {
        @Test
        fun `deleteFeature - marks feature as inactive`() {
            val id = UUID.randomUUID()
            val entity = createFeatureEntity(id = id)

            every { featureRepository.findByIdOrNull(id) } returns entity
            every { featureRepository.save(any()) } returns entity

            featureService.deleteFeature(id)

            assertFalse(entity.isActive)
            verify { featureRepository.findByIdOrNull(id) }
            verify { featureRepository.save(entity) }
        }

        @Test
        fun `deleteFeature - throws EntityNotFoundException when feature not found`() {
            val id = UUID.randomUUID()

            every { featureRepository.findByIdOrNull(id) } returns null

            val exception =
                assertThrows<EntityNotFoundException> {
                    featureService.deleteFeature(id)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { featureRepository.findByIdOrNull(id) }
            verify(exactly = 0) { featureRepository.save(any()) }
        }
    }

    // Helper
    private fun createFeatureEntity(
        id: UUID = UUID.randomUUID(),
        featureKey: String = "test_flag",
        featureType: FeatureFlagType = FeatureFlagType.STRING,
        defaultValue: String = "default",
        description: String? = "Test flag",
        isActive: Boolean = true,
    ): FeatureEntity =
        FeatureEntity(
            id = id,
            featureKey = featureKey,
            featureType = featureType,
            defaultValue = defaultValue,
            description = description,
            isActive = isActive,
            createdAt = ZonedDateTime.now(),
            updatedAt = ZonedDateTime.now(),
        )
}
