package com.nikshet.ab.feature.controller

import com.nikshet.ab.auth.component.UserArgumentResolver
import com.nikshet.ab.auth.component.UserIdArgumentResolver
import com.nikshet.ab.auth.config.TestSecurityConfig
import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.feature.dto.request.TagCreateRequest
import com.nikshet.ab.feature.exception.TagAlreadyExists
import com.nikshet.ab.feature.service.FeatureTagService
import com.nikshet.ab.feature.testconfig.FeatureTestConfig
import com.nikshet.ab.feature.testdata.FeatureTestDataFactory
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
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import java.util.*

@WebMvcTest(
    controllers = [FeatureTagController::class],
    excludeFilters = [
        ComponentScan.Filter(
            type = FilterType.ASSIGNABLE_TYPE,
            classes = [
                com.nikshet.ab.security.component.JwtAuthenticationFilter::class,
            ],
        ),
    ],
)
@Import(TestSecurityConfig::class, UserArgumentResolver::class, UserIdArgumentResolver::class, FeatureTestConfig::class)
class FeatureTagControllerWebMvcTest(
    @Autowired val mockMvc: MockMvc,
    @Autowired val featureTagService: FeatureTagService,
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
    inner class GetAllTagsTests {
        @Test
        fun `getAllTags - returns paginated list of tags for admin`() {
            val tagResponse = FeatureTestDataFactory.createTagResponse()
            val pageResponse = PageImpl(listOf(tagResponse))

            every { featureTagService.getAllTags(any<Pageable>()) } returns pageResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/feature-tags") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.content").isArray
                        jsonPath("$.content[0].tagName").value(tagResponse.tagName)
                    }
            }

            verify { featureTagService.getAllTags(any()) }
        }

        @Test
        fun `getAllTags - returns paginated list of tags for viewer`() {
            val tagResponse = FeatureTestDataFactory.createTagResponse()
            val pageResponse = PageImpl(listOf(tagResponse))

            every { featureTagService.getAllTags(any<Pageable>()) } returns pageResponse

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/feature-tags") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureTagService.getAllTags(any()) }
        }
    }

    @Nested
    inner class GetTagByIdTests {
        @Test
        fun `getTagById - returns tag when found for admin`() {
            val tagId = UUID.randomUUID()
            val tagResponse = FeatureTestDataFactory.createTagResponse(id = tagId, tagName = "test_tag")

            every { featureTagService.getTagById(tagId) } returns tagResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(tagId.toString())
                        jsonPath("$.tagName").value("test_tag")
                    }
            }

            verify { featureTagService.getTagById(tagId) }
        }

        @Test
        fun `getTagById - returns tag when found for viewer`() {
            val tagId = UUID.randomUUID()
            val tagResponse = FeatureTestDataFactory.createTagResponse(id = tagId, tagName = "test_tag")

            every { featureTagService.getTagById(tagId) } returns tagResponse

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureTagService.getTagById(tagId) }
        }

        @Test
        fun `getTagById - returns 404 when tag not found`() {
            val tagId = UUID.randomUUID()

            every { featureTagService.getTagById(tagId) } throws EntityNotFoundException("Tag not found")

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { featureTagService.getTagById(tagId) }
        }
    }

    @Nested
    inner class GetTagByNameTests {
        @Test
        fun `getTagByName - returns tag when found for admin`() {
            val tagName = "important"
            val tagResponse = FeatureTestDataFactory.createTagResponse(tagName = tagName)

            every { featureTagService.getTagByName(tagName) } returns tagResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/feature-tags/name/$tagName") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.tagName").value(tagName)
                    }
            }

            verify { featureTagService.getTagByName(tagName) }
        }

        @Test
        fun `getTagByName - returns tag when found for viewer`() {
            val tagName = "important"
            val tagResponse = FeatureTestDataFactory.createTagResponse(tagName = tagName)

            every { featureTagService.getTagByName(tagName) } returns tagResponse

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/feature-tags/name/$tagName") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureTagService.getTagByName(tagName) }
        }

        @Test
        fun `getTagByName - returns 404 when tag not found`() {
            val tagName = "nonexistent"

            every { featureTagService.getTagByName(tagName) } throws EntityNotFoundException("Tag not found")

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/feature-tags/name/$tagName") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { featureTagService.getTagByName(tagName) }
        }
    }

    @Nested
    inner class CreateTagTests {
        @Test
        fun `createTag - valid request returns 201 for admin`() {
            val request = FeatureTestDataFactory.validTagCreateRequest()
            val tagResponse =
                FeatureTestDataFactory.createTagResponse(
                    tagName = request.tagName,
                    description = request.description,
                )

            every { featureTagService.createTag(any()) } returns tagResponse

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/feature-tags") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                        jsonPath("$.tagName").value(request.tagName)
                        jsonPath("$.description").value(request.description)
                    }
            }

            verify { featureTagService.createTag(any()) }
        }

        @Test
        fun `createTag - valid request returns 201 for experimenter`() {
            val request = FeatureTestDataFactory.validTagCreateRequest()
            val tagResponse =
                FeatureTestDataFactory.createTagResponse(
                    tagName = request.tagName,
                    description = request.description,
                )

            every { featureTagService.createTag(any()) } returns tagResponse

            withAuth(experimenter) {
                mockMvc
                    .post("/api/v1/feature-tags") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                    }
            }

            verify { featureTagService.createTag(any()) }
        }

        @Test
        fun `createTag - invalid request returns 400`() {
            val invalidRequest =
                TagCreateRequest(
                    tagName = "", // blank → invalid
                    description = null,
                )

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/feature-tags") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(invalidRequest)
                    }.andExpect {
                        status { isBadRequest() }
                    }
            }
        }

        @Test
        fun `createTag - returns 409 when tag already exists`() {
            val request = FeatureTestDataFactory.validTagCreateRequest()

            every { featureTagService.createTag(any()) } throws TagAlreadyExists("Tag already exists")

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/feature-tags") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isConflict() }
                    }
            }

            verify { featureTagService.createTag(any()) }
        }

        @Test
        fun `createTag - returns 403 for viewer`() {
            val request = FeatureTestDataFactory.validTagCreateRequest()

            withAuth(viewer) {
                mockMvc
                    .post("/api/v1/feature-tags") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Test
    fun `bulkCreateTags - valid request returns 201 for admin`() {
        val requests =
            listOf(
                FeatureTestDataFactory.validTagCreateRequest("tag_a", "Description A"),
                FeatureTestDataFactory.validTagCreateRequest("tag_b", "Description B"),
            )
        val responses =
            requests.map { req ->
                FeatureTestDataFactory.createTagResponse(tagName = req.tagName, description = req.description)
            }

        every { featureTagService.bulkCreateTags(any()) } returns responses

        withAuth(admin) {
            mockMvc
                .post("/api/v1/feature-tags/bulk") {
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(requests)
                }.andExpect {
                    status { isCreated() }
                    jsonPath("$").isArray
                    jsonPath("$.length()").value(2)
                    jsonPath("$[0].tagName").value("tag_a")
                    jsonPath("$[0].description").value("Description A")
                    jsonPath("$[1].tagName").value("tag_b")
                    jsonPath("$[1].description").value("Description B")
                }
        }

        verify { featureTagService.bulkCreateTags(any()) }
    }

    @Test
    fun `bulkCreateTags - valid request returns 201 for experimenter`() {
        val requests =
            listOf(
                FeatureTestDataFactory.validTagCreateRequest("exp_tag", "Experimenter tag"),
            )
        val responses =
            listOf(
                FeatureTestDataFactory.createTagResponse(tagName = "exp_tag", description = "Experimenter tag"),
            )

        every { featureTagService.bulkCreateTags(any()) } returns responses

        withAuth(experimenter) {
            mockMvc
                .post("/api/v1/feature-tags/bulk") {
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(requests)
                }.andExpect {
                    status { isCreated() }
                    jsonPath("$").isArray
                    jsonPath("$.length()").value(1)
                    jsonPath("$[0].tagName").value("exp_tag")
                }
        }

        verify { featureTagService.bulkCreateTags(any()) }
    }

    @Test
    fun `bulkCreateTags - empty list returns 201 with empty array`() {
        every { featureTagService.bulkCreateTags(any()) } returns emptyList()

        withAuth(admin) {
            mockMvc
                .post("/api/v1/feature-tags/bulk") {
                    contentType = MediaType.APPLICATION_JSON
                    content = "[]"
                }.andExpect {
                    status { isCreated() }
                    jsonPath("$").isArray
                    jsonPath("$.length()").value(0)
                }
        }

        verify { featureTagService.bulkCreateTags(any()) }
    }

    @Test
    fun `bulkCreateTags - invalid request returns 400 (blank tagName)`() {
        val invalidRequests =
            listOf(
                TagCreateRequest(tagName = "", description = null),
            )

        withAuth(admin) {
            mockMvc
                .post("/api/v1/feature-tags/bulk") {
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(invalidRequests)
                }.andExpect {
                    status { isBadRequest() }
                }
        }
    }

    @Test
    fun `bulkCreateTags - returns 409 when any tag already exists`() {
        val requests =
            listOf(
                FeatureTestDataFactory.validTagCreateRequest("existing_tag", "Already exists"),
            )

        every { featureTagService.bulkCreateTags(any()) } throws TagAlreadyExists("Tag already exists")

        withAuth(admin) {
            mockMvc
                .post("/api/v1/feature-tags/bulk") {
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(requests)
                }.andExpect {
                    status { isConflict() }
                }
        }

        verify { featureTagService.bulkCreateTags(any()) }
    }

    @Test
    fun `bulkCreateTags - returns 409 when duplicate tag names in batch`() {
        val requests =
            listOf(
                FeatureTestDataFactory.validTagCreateRequest("dup"),
                FeatureTestDataFactory.validTagCreateRequest("dup"),
            )

        every { featureTagService.bulkCreateTags(any()) } throws TagAlreadyExists("Duplicate tag name in request")

        withAuth(admin) {
            mockMvc
                .post("/api/v1/feature-tags/bulk") {
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(requests)
                }.andExpect {
                    status { isConflict() }
                }
        }

        verify { featureTagService.bulkCreateTags(any()) }
    }

    @Test
    fun `bulkCreateTags - returns 403 for viewer`() {
        val requests =
            listOf(
                FeatureTestDataFactory.validTagCreateRequest("viewer_tag"),
            )

        withAuth(viewer) {
            mockMvc
                .post("/api/v1/feature-tags/bulk") {
                    contentType = MediaType.APPLICATION_JSON
                    content = objectMapper.writeValueAsString(requests)
                }.andExpect {
                    status { isForbidden() }
                }
        }
    }

    @Nested
    inner class UpdateTagTests {
        @Test
        fun `updateTag - valid request returns 200 for admin`() {
            val tagId = UUID.randomUUID()
            val request = FeatureTestDataFactory.validTagUpdateRequest()
            val tagResponse =
                FeatureTestDataFactory.createTagResponse(
                    id = tagId,
                    description = request.description,
                )

            every { featureTagService.updateTag(tagId, any()) } returns tagResponse

            withAuth(admin) {
                mockMvc
                    .put("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(tagId.toString())
                        jsonPath("$.description").value(request.description)
                    }
            }

            verify { featureTagService.updateTag(tagId, any()) }
        }

        @Test
        fun `updateTag - valid request returns 200 for experimenter`() {
            val tagId = UUID.randomUUID()
            val request = FeatureTestDataFactory.validTagUpdateRequest()
            val tagResponse =
                FeatureTestDataFactory.createTagResponse(
                    id = tagId,
                    description = request.description,
                )

            every { featureTagService.updateTag(tagId, any()) } returns tagResponse

            withAuth(experimenter) {
                mockMvc
                    .put("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureTagService.updateTag(tagId, any()) }
        }

        @Test
        fun `updateTag - returns 404 when tag not found`() {
            val tagId = UUID.randomUUID()
            val request = FeatureTestDataFactory.validTagUpdateRequest()

            every { featureTagService.updateTag(tagId, any()) } throws EntityNotFoundException("Tag not found")

            withAuth(admin) {
                mockMvc
                    .put("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { featureTagService.updateTag(tagId, any()) }
        }

        @Test
        fun `updateTag - returns 403 for viewer`() {
            val tagId = UUID.randomUUID()
            val request = FeatureTestDataFactory.validTagUpdateRequest()

            withAuth(viewer) {
                mockMvc
                    .put("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Nested
    inner class DeleteTagTests {
        @Test
        fun `deleteTag - returns 204 when successful for admin`() {
            val tagId = UUID.randomUUID()

            every { featureTagService.deleteTag(tagId) } returns Unit

            withAuth(admin) {
                mockMvc
                    .delete("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNoContent() }
                    }
            }

            verify { featureTagService.deleteTag(tagId) }
        }

        @Test
        fun `deleteTag - returns 204 when successful for experimenter`() {
            val tagId = UUID.randomUUID()

            every { featureTagService.deleteTag(tagId) } returns Unit

            withAuth(experimenter) {
                mockMvc
                    .delete("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNoContent() }
                    }
            }

            verify { featureTagService.deleteTag(tagId) }
        }

        @Test
        fun `deleteTag - returns 404 when tag not found`() {
            val tagId = UUID.randomUUID()

            every { featureTagService.deleteTag(tagId) } throws EntityNotFoundException("Tag not found")

            withAuth(admin) {
                mockMvc
                    .delete("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { featureTagService.deleteTag(tagId) }
        }

        @Test
        fun `deleteTag - returns 403 for viewer`() {
            val tagId = UUID.randomUUID()

            withAuth(viewer) {
                mockMvc
                    .delete("/api/v1/feature-tags/$tagId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }
}
