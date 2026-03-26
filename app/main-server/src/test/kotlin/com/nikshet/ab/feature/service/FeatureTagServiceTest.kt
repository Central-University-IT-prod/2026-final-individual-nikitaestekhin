package com.nikshet.ab.feature.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.feature.entity.FeatureTagEntity
import com.nikshet.ab.feature.exception.TagAlreadyExists
import com.nikshet.ab.feature.repository.FeatureTagRepository
import com.nikshet.ab.feature.testdata.FeatureTestDataFactory
import io.mockk.*
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import java.time.ZonedDateTime
import java.util.*
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class FeatureTagServiceTest {
    private lateinit var featureTagRepository: FeatureTagRepository
    private lateinit var featureTagService: FeatureTagService

    @BeforeEach
    fun setup() {
        featureTagRepository = mockk(relaxed = true)
        featureTagService = FeatureTagService(featureTagRepository)
    }

    @AfterEach
    fun cleanup() {
        clearAllMocks()
    }

    @Nested
    inner class GetAllTagsTests {
        @Test
        fun `getAllTags - returns paginated list of tags`() {
            val tagEntity = createTagEntity(tagName = "ui_component")
            val page = PageImpl(listOf(tagEntity))
            val pageable = mockk<Pageable>()

            every { featureTagRepository.findAll(pageable) } returns page

            val result = featureTagService.getAllTags(pageable)

            assertNotNull(result)
            assertEquals(1, result.totalElements)
            assertEquals("ui_component", result.content[0].tagName)
            verify { featureTagRepository.findAll(pageable) }
        }
    }

    @Nested
    inner class GetTagByIdTests {
        @Test
        fun `getTagById - returns tag when found`() {
            val id = UUID.randomUUID()
            val entity = createTagEntity(id = id, tagName = "important")

            every { featureTagRepository.findById(id) } returns Optional.of(entity)

            val result = featureTagService.getTagById(id)

            assertNotNull(result)
            assertEquals(id, result.id)
            assertEquals("important", result.tagName)
            verify { featureTagRepository.findById(id) }
        }

        @Test
        fun `getTagById - throws EntityNotFoundException when not found`() {
            val id = UUID.randomUUID()

            every { featureTagRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    featureTagService.getTagById(id)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { featureTagRepository.findById(id) }
        }
    }

    @Nested
    inner class GetTagByNameTests {
        @Test
        fun `getTagByName - returns tag when found`() {
            val tagName = "experimental"
            val entity = createTagEntity(tagName = tagName)

            every { featureTagRepository.findByTagName(tagName) } returns entity

            val result = featureTagService.getTagByName(tagName)

            assertNotNull(result)
            assertEquals(tagName, result.tagName)
            verify { featureTagRepository.findByTagName(tagName) }
        }

        @Test
        fun `getTagByName - throws EntityNotFoundException when not found`() {
            val tagName = "nonexistent"

            every { featureTagRepository.findByTagName(tagName) } returns null

            val exception =
                assertThrows<EntityNotFoundException> {
                    featureTagService.getTagByName(tagName)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { featureTagRepository.findByTagName(tagName) }
        }
    }

    @Nested
    inner class CreateTagTests {
        @Test
        fun `createTag - creates and returns new tag`() {
            val request = FeatureTestDataFactory.validTagCreateRequest("new_tag", "New tag description")
            val id = UUID.randomUUID()
            val entitySlot = slot<FeatureTagEntity>()

            every { featureTagRepository.existsByTagName(request.tagName) } returns false
            every { featureTagRepository.save(capture(entitySlot)) } answers {
                entitySlot.captured.apply { this.id = id }
            }

            val result = featureTagService.createTag(request)

            assertNotNull(result)
            assertEquals(request.tagName, result.tagName)
            assertEquals(request.description, result.description)
            verify { featureTagRepository.existsByTagName(request.tagName) }
            verify { featureTagRepository.save(any()) }
        }

        @Test
        fun `createTag - throws TagAlreadyExists when tag already exists`() {
            val request = FeatureTestDataFactory.validTagCreateRequest("existing_tag")

            every { featureTagRepository.existsByTagName(request.tagName) } returns true

            val exception =
                assertThrows<TagAlreadyExists> {
                    featureTagService.createTag(request)
                }

            assertEquals(exception.message?.contains("already exists"), true)
            verify { featureTagRepository.existsByTagName(request.tagName) }
            verify(exactly = 0) { featureTagRepository.save(any()) }
        }
    }

    @Nested
    inner class BulkCreateTagsTests {
        @Test
        fun `bulkCreateTags - creates multiple tags successfully`() {
            val requests =
                listOf(
                    FeatureTestDataFactory.validTagCreateRequest("tag_a", "Description A"),
                    FeatureTestDataFactory.validTagCreateRequest("tag_b", "Description B"),
                )

            every { featureTagRepository.findByTagNameIn(setOf("tag_a", "tag_b")) } returns emptyList()
            every { featureTagRepository.saveAll(any<Iterable<FeatureTagEntity>>()) } answers {
                val entities = arg<List<FeatureTagEntity>>(0)
                entities.mapIndexed { _, entity ->
                    entity.id = UUID.randomUUID()
                    entity
                }
            }

            val result = featureTagService.bulkCreateTags(requests)

            assertEquals(2, result.size)
            assertEquals("tag_a", result[0].tagName)
            assertEquals("tag_b", result[1].tagName)
            verify { featureTagRepository.findByTagNameIn(any()) }
            verify { featureTagRepository.saveAll(any<Iterable<FeatureTagEntity>>()) }
        }

        @Test
        fun `bulkCreateTags - returns empty list for empty input`() {
            val result = featureTagService.bulkCreateTags(emptyList())
            assertEquals(0, result.size)
        }

        @Test
        fun `bulkCreateTags - throws TagAlreadyExists when duplicate in batch`() {
            val requests =
                listOf(
                    FeatureTestDataFactory.validTagCreateRequest("duplicate"),
                    FeatureTestDataFactory.validTagCreateRequest("duplicate"),
                )

            val exception =
                assertThrows<TagAlreadyExists> {
                    featureTagService.bulkCreateTags(requests)
                }

            assertEquals(exception.message?.contains("Duplicate tag name in request"), true)
            verify(exactly = 0) { featureTagRepository.findByTagNameIn(any()) }
            verify(exactly = 0) { featureTagRepository.saveAll(any<Iterable<FeatureTagEntity>>()) }
        }

        @Test
        fun `bulkCreateTags - throws TagAlreadyExists when tag exists in DB`() {
            val requests =
                listOf(
                    FeatureTestDataFactory.validTagCreateRequest("existing_in_db"),
                )
            val existingEntity = createTagEntity(tagName = "existing_in_db")

            every { featureTagRepository.findByTagNameIn(setOf("existing_in_db")) } returns listOf(existingEntity)

            val exception =
                assertThrows<TagAlreadyExists> {
                    featureTagService.bulkCreateTags(requests)
                }

            assertEquals(exception.message?.contains("already exists"), true)
            verify { featureTagRepository.findByTagNameIn(any()) }
            verify(exactly = 0) { featureTagRepository.saveAll(any<Iterable<FeatureTagEntity>>()) }
        }
    }

    @Nested
    inner class UpdateTagTests {
        @Test
        fun `updateTag - updates description successfully`() {
            val id = UUID.randomUUID()
            val request = FeatureTestDataFactory.validTagUpdateRequest("Updated description")
            val existingEntity = createTagEntity(id = id, tagName = "test_tag")

            every { featureTagRepository.findById(id) } returns Optional.of(existingEntity)
            every { featureTagRepository.save(any()) } returns existingEntity

            val result = featureTagService.updateTag(id, request)

            assertNotNull(result)
            assertEquals("Updated description", result.description)
            verify { featureTagRepository.findById(id) }
            verify { featureTagRepository.save(any()) }
        }

        @Test
        fun `updateTag - throws EntityNotFoundException when tag not found`() {
            val id = UUID.randomUUID()
            val request = FeatureTestDataFactory.validTagUpdateRequest()

            every { featureTagRepository.findById(id) } returns Optional.empty()

            val exception =
                assertThrows<EntityNotFoundException> {
                    featureTagService.updateTag(id, request)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { featureTagRepository.findById(id) }
            verify(exactly = 0) { featureTagRepository.save(any()) }
        }
    }

    @Nested
    inner class DeleteTagTests {
        @Test
        fun `deleteTag - deletes tag successfully`() {
            val id = UUID.randomUUID()

            every { featureTagRepository.existsById(id) } returns true
            every { featureTagRepository.deleteById(id) } returns Unit

            featureTagService.deleteTag(id)

            verify { featureTagRepository.existsById(id) }
            verify { featureTagRepository.deleteById(id) }
        }

        @Test
        fun `deleteTag - throws EntityNotFoundException when tag not found`() {
            val id = UUID.randomUUID()

            every { featureTagRepository.existsById(id) } returns false

            val exception =
                assertThrows<EntityNotFoundException> {
                    featureTagService.deleteTag(id)
                }

            assertEquals(exception.message?.contains("not found"), true)
            verify { featureTagRepository.existsById(id) }
            verify(exactly = 0) { featureTagRepository.deleteById(any()) }
        }
    }

    // Helper
    private fun createTagEntity(
        id: UUID = UUID.randomUUID(),
        tagName: String = "test_tag",
        description: String? = "Test description",
    ): FeatureTagEntity =
        FeatureTagEntity(
            id = id,
            tagName = tagName,
            description = description,
            createdAt = ZonedDateTime.now(),
        )
}
