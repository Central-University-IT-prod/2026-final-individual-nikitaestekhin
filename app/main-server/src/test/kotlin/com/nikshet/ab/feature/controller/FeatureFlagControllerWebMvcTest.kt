package com.nikshet.ab.feature.controller

import com.nikshet.ab.auth.component.UserArgumentResolver
import com.nikshet.ab.auth.component.UserIdArgumentResolver
import com.nikshet.ab.auth.config.TestSecurityConfig
import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.feature.dto.request.FeatureCreateRequest
import com.nikshet.ab.feature.service.FeatureService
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
    controllers = [FeatureController::class],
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
class FeatureFlagControllerWebMvcTest(
    @Autowired val mockMvc: MockMvc,
    @Autowired val featureFlagService: FeatureService,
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
    inner class GetAllFeaturesTests {
        @Test
        fun `getAllFeatures - returns paginated list of features for admin`() {
            val featureResponse = FeatureTestDataFactory.createFeatureResponse()
            val pageResponse = PageImpl(listOf(featureResponse))

            every {
                featureFlagService.getAllFeatures(
                    any(),
                    any(),
                    any(),
                    any(),
                    any<Pageable>(),
                )
            } returns pageResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/features") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.content").isArray
                        jsonPath("$.content[0].featureKey").value(featureResponse.featureKey)
                        jsonPath("$.content[0].defaultValue").value(featureResponse.defaultValue)
                    }
            }

            verify { featureFlagService.getAllFeatures(null, null, null, null, any()) }
        }

        @Test
        fun `getAllFeatures - returns paginated list of features for viewer`() {
            val featureResponse = FeatureTestDataFactory.createFeatureResponse()
            val pageResponse = PageImpl(listOf(featureResponse))

            every {
                featureFlagService.getAllFeatures(
                    any(),
                    any(),
                    any(),
                    any(),
                    any<Pageable>(),
                )
            } returns pageResponse

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/features") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureFlagService.getAllFeatures(null, null, null, null, any()) }
        }

        @Test
        fun `getAllFeatures - filters by featureKey`() {
            val featureKey = "button_color"
            val featureResponse = FeatureTestDataFactory.createFeatureResponse(featureKey = featureKey)
            val pageResponse = PageImpl(listOf(featureResponse))

            every {
                featureFlagService.getAllFeatures(
                    featureKey,
                    any(),
                    any(),
                    any(),
                    any<Pageable>(),
                )
            } returns pageResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/features?featureKey=$featureKey") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureFlagService.getAllFeatures(featureKey, null, null, null, any()) }
        }

        @Test
        fun `getAllFeatures - filters by featureType`() {
            val featureType = com.nikshet.ab.feature.domain.FeatureFlagType.STRING
            val featureResponse = FeatureTestDataFactory.createFeatureResponse(featureType = featureType)
            val pageResponse = PageImpl(listOf(featureResponse))

            every {
                featureFlagService.getAllFeatures(
                    any(),
                    featureType,
                    any(),
                    any(),
                    any<Pageable>(),
                )
            } returns pageResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/features?featureType=STRING") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureFlagService.getAllFeatures(null, featureType, null, null, any()) }
        }

        @Test
        fun `getAllFeatures - filters by isActive`() {
            val isActive = true
            val featureResponse = FeatureTestDataFactory.createFeatureResponse(isActive = isActive)
            val pageResponse = PageImpl(listOf(featureResponse))

            every {
                featureFlagService.getAllFeatures(
                    any(),
                    any(),
                    isActive,
                    any(),
                    any<Pageable>(),
                )
            } returns pageResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/features?isActive=true") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureFlagService.getAllFeatures(null, null, isActive, null, any()) }
        }
    }

    @Nested
    inner class GetFeatureByIdTests {
        @Test
        fun `getFeatureById - returns feature when found for admin`() {
            val featureId = UUID.randomUUID()
            val featureResponse = FeatureTestDataFactory.createFeatureResponse(id = featureId)

            every { featureFlagService.getFeatureById(featureId) } returns featureResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(featureId.toString())
                        jsonPath("$.featureKey").value(featureResponse.featureKey)
                    }
            }

            verify { featureFlagService.getFeatureById(featureId) }
        }

        @Test
        fun `getFeatureById - returns feature when found for viewer`() {
            val featureId = UUID.randomUUID()
            val featureResponse = FeatureTestDataFactory.createFeatureResponse(id = featureId)

            every { featureFlagService.getFeatureById(featureId) } returns featureResponse

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(featureId.toString())
                    }
            }

            verify { featureFlagService.getFeatureById(featureId) }
        }

        @Test
        fun `getFeatureById - returns 404 when feature not found`() {
            val featureId = UUID.randomUUID()

            every { featureFlagService.getFeatureById(featureId) } throws EntityNotFoundException("Feature not found")

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { featureFlagService.getFeatureById(featureId) }
        }
    }

    @Nested
    inner class GetFeatureByKeyTests {
        @Test
        fun `getFeatureByKey - returns feature when found for admin`() {
            val featureKey = "button_color"
            val featureResponse = FeatureTestDataFactory.createFeatureResponse(featureKey = featureKey)

            every { featureFlagService.getFeatureByKey(featureKey) } returns featureResponse

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/features/key/$featureKey") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.featureKey").value(featureKey)
                    }
            }

            verify { featureFlagService.getFeatureByKey(featureKey) }
        }

        @Test
        fun `getFeatureByKey - returns feature when found for viewer`() {
            val featureKey = "button_color"
            val featureResponse = FeatureTestDataFactory.createFeatureResponse(featureKey = featureKey)

            every { featureFlagService.getFeatureByKey(featureKey) } returns featureResponse

            withAuth(viewer) {
                mockMvc
                    .get("/api/v1/features/key/$featureKey") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureFlagService.getFeatureByKey(featureKey) }
        }

        @Test
        fun `getFeatureByKey - returns 404 when feature not found`() {
            val featureKey = "nonexistent"

            every { featureFlagService.getFeatureByKey(featureKey) } throws EntityNotFoundException("Feature not found")

            withAuth(admin) {
                mockMvc
                    .get("/api/v1/features/key/$featureKey") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { featureFlagService.getFeatureByKey(featureKey) }
        }
    }

    @Nested
    inner class CreateFeatureTests {
        @Test
        fun `createFeature - valid request returns 201 for admin`() {
            val request = FeatureTestDataFactory.validFeatureCreateRequest()
            val featureResponse =
                FeatureTestDataFactory.createFeatureResponse(
                    featureKey = request.featureKey,
                    defaultValue = request.defaultValue,
                )

            every { featureFlagService.createFeature(any()) } returns featureResponse

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/features") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                        jsonPath("$.featureKey").value(request.featureKey)
                        jsonPath("$.defaultValue").value(request.defaultValue)
                    }
            }

            verify { featureFlagService.createFeature(any()) }
        }

        @Test
        fun `createFeature - valid request returns 201 for experimenter`() {
            val request = FeatureTestDataFactory.validFeatureCreateRequest()
            val featureResponse =
                FeatureTestDataFactory.createFeatureResponse(
                    featureKey = request.featureKey,
                    defaultValue = request.defaultValue,
                )

            every { featureFlagService.createFeature(any()) } returns featureResponse

            withAuth(experimenter) {
                mockMvc
                    .post("/api/v1/features") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                    }
            }

            verify { featureFlagService.createFeature(any()) }
        }

        @Test
        fun `createFeature - invalid request returns 400`() {
            val invalidRequest =
                FeatureCreateRequest(
                    featureKey = "", // invalid - blank
                    featureType = com.nikshet.ab.feature.domain.FeatureFlagType.STRING,
                    featureTypeMetadata =
                        com.nikshet.ab.feature.dto.common
                            .FeatureTypeMetadataDto(),
                    defaultValue = "test",
                    description = null,
                    tags = null,
                )

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/features") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(invalidRequest)
                    }.andExpect {
                        status { isBadRequest() }
                    }
            }
        }

        @Test
        fun `createFeature - returns 403 for viewer`() {
            val request = FeatureTestDataFactory.validFeatureCreateRequest()
            val requestString = objectMapper.writeValueAsString(request)

            withAuth(viewer) {
                mockMvc
                    .post("/api/v1/features") {
                        contentType = MediaType.APPLICATION_JSON
                        content = requestString
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Nested
    inner class BulkCreateFeaturesTests {
        @Test
        fun `bulkCreateFeatures - valid request returns 201 for admin`() {
            val request = FeatureTestDataFactory.validFeatureBulkCreateRequest()
            val results =
                request.features.mapIndexed { index, feature ->
                    FeatureTestDataFactory.createBulkCreateSuccess(
                        index = index,
                        feature = FeatureTestDataFactory.createFeatureResponse(featureKey = feature.featureKey),
                    )
                }
            val response = FeatureTestDataFactory.createFeatureBulkCreateResponse(*results.toTypedArray())

            every { featureFlagService.bulkCreateFeatures(any()) } returns response

            withAuth(admin) {
                mockMvc
                    .post("/api/v1/features/bulk") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                        jsonPath("$.results").isArray
                        jsonPath("$.results.length()").value(request.features.size)
                        jsonPath("$.results[0].type").value("success")
                        jsonPath("$.results[0].feature.featureKey").value(request.features[0].featureKey)
                    }
            }

            verify { featureFlagService.bulkCreateFeatures(any()) }
        }

        @Test
        fun `bulkCreateFeatures - valid request returns 201 for experimenter`() {
            val request = FeatureTestDataFactory.validFeatureBulkCreateRequest()
            val results =
                listOf(
                    FeatureTestDataFactory.createBulkCreateSuccess(0),
                    FeatureTestDataFactory.createBulkCreateError(1, "VALIDATION_ERROR", "Invalid feature key"),
                )
            val response = FeatureTestDataFactory.createFeatureBulkCreateResponse(*results.toTypedArray())

            every { featureFlagService.bulkCreateFeatures(any()) } returns response

            withAuth(experimenter) {
                mockMvc
                    .post("/api/v1/features/bulk") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isCreated() }
                        jsonPath("$.results").isArray
                        jsonPath("$.results[1].type").value("error")
                        jsonPath("$.results[1].errorCode").value("VALIDATION_ERROR")
                    }
            }

            verify { featureFlagService.bulkCreateFeatures(any()) }
        }

        @Test
        fun `bulkCreateFeatures - returns 403 for viewer`() {
            val request = FeatureTestDataFactory.validFeatureBulkCreateRequest()

            withAuth(viewer) {
                mockMvc
                    .post("/api/v1/features/bulk") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Nested
    inner class UpdateFeatureTests {
        @Test
        fun `updateFeature - valid request returns 200 for admin`() {
            val featureId = UUID.randomUUID()
            val request = FeatureTestDataFactory.validFeatureUpdateRequest()
            val featureResponse =
                FeatureTestDataFactory.createFeatureResponse(
                    id = featureId,
                    defaultValue = request.defaultValue ?: "default",
                )

            every { featureFlagService.updateFeature(featureId, any()) } returns featureResponse

            withAuth(admin) {
                mockMvc
                    .put("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isOk() }
                        jsonPath("$.id").value(featureId.toString())
                    }
            }

            verify { featureFlagService.updateFeature(featureId, any()) }
        }

        @Test
        fun `updateFeature - valid request returns 200 for experimenter`() {
            val featureId = UUID.randomUUID()
            val request = FeatureTestDataFactory.validFeatureUpdateRequest()
            val featureResponse =
                FeatureTestDataFactory.createFeatureResponse(
                    id = featureId,
                    defaultValue = request.defaultValue ?: "default",
                )

            every { featureFlagService.updateFeature(featureId, any()) } returns featureResponse

            withAuth(experimenter) {
                mockMvc
                    .put("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isOk() }
                    }
            }

            verify { featureFlagService.updateFeature(featureId, any()) }
        }

        @Test
        fun `updateFeature - returns 404 when feature not found`() {
            val featureId = UUID.randomUUID()
            val request = FeatureTestDataFactory.validFeatureUpdateRequest()

            every {
                featureFlagService.updateFeature(
                    featureId,
                    any(),
                )
            } throws EntityNotFoundException("Feature not found")

            withAuth(admin) {
                mockMvc
                    .put("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { featureFlagService.updateFeature(featureId, any()) }
        }

        @Test
        fun `updateFeature - returns 403 for viewer`() {
            val featureId = UUID.randomUUID()
            val request = FeatureTestDataFactory.validFeatureUpdateRequest()

            withAuth(viewer) {
                mockMvc
                    .put("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                        content = objectMapper.writeValueAsString(request)
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }

    @Nested
    inner class DeleteFeatureTests {
        @Test
        fun `deleteFeature - returns 204 when successful for admin`() {
            val featureId = UUID.randomUUID()

            every { featureFlagService.deleteFeature(featureId) } returns Unit

            withAuth(admin) {
                mockMvc
                    .delete("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNoContent() }
                    }
            }

            verify { featureFlagService.deleteFeature(featureId) }
        }

        @Test
        fun `deleteFeature - returns 204 when successful for experimenter`() {
            val featureId = UUID.randomUUID()

            every { featureFlagService.deleteFeature(featureId) } returns Unit

            withAuth(experimenter) {
                mockMvc
                    .delete("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNoContent() }
                    }
            }

            verify { featureFlagService.deleteFeature(featureId) }
        }

        @Test
        fun `deleteFeature - returns 404 when feature not found`() {
            val featureId = UUID.randomUUID()

            every { featureFlagService.deleteFeature(featureId) } throws EntityNotFoundException("Feature not found")

            withAuth(admin) {
                mockMvc
                    .delete("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isNotFound() }
                    }
            }

            verify { featureFlagService.deleteFeature(featureId) }
        }

        @Test
        fun `deleteFeature - returns 403 for viewer`() {
            val featureId = UUID.randomUUID()

            withAuth(viewer) {
                mockMvc
                    .delete("/api/v1/features/$featureId") {
                        contentType = MediaType.APPLICATION_JSON
                    }.andExpect {
                        status { isForbidden() }
                    }
            }
        }
    }
}
