package com.nikshet.ab.feature.testdata

import com.nikshet.ab.feature.domain.FeatureFlagType
import com.nikshet.ab.feature.dto.common.FeatureTypeMetadataDto
import com.nikshet.ab.feature.dto.request.*
import com.nikshet.ab.feature.dto.response.BulkCreateItemResult
import com.nikshet.ab.feature.dto.response.FeatureBulkCreateResponse
import com.nikshet.ab.feature.dto.response.FeatureFlagResponse
import com.nikshet.ab.feature.dto.response.TagResponse
import com.nikshet.ab.feature.entity.FeatureEntity
import com.nikshet.ab.feature.entity.FeatureTagEntity
import java.time.ZonedDateTime
import java.util.*

object FeatureTestDataFactory {
    // Feature Flag Requests
    fun validFeatureCreateRequest(
        featureKey: String = "test_feature",
        featureType: FeatureFlagType = FeatureFlagType.STRING,
        defaultValue: String = "default_value",
        description: String? = "Test feature description",
        tags: List<String>? = listOf("tag1", "tag2"),
    ): FeatureCreateRequest =
        FeatureCreateRequest(
            featureKey = featureKey,
            featureType = featureType,
            featureTypeMetadata = FeatureTypeMetadataDto(),
            defaultValue = defaultValue,
            description = description,
            tags = tags,
        )

    fun validFeatureUpdateRequest(
        description: String? = "Updated description",
        defaultValue: String? = "new_default",
        isActive: Boolean? = true,
        tags: List<String>? = listOf("updated_tag"),
    ): FeatureUpdateRequest =
        FeatureUpdateRequest(
            description = description,
            defaultValue = defaultValue,
            isActive = isActive,
            tags = tags,
        )

    fun validFeatureBulkCreateRequest(vararg features: FeatureCreateRequest): FeatureBulkCreateRequest =
        FeatureBulkCreateRequest(
            features =
                if (features.isEmpty()) {
                    listOf(
                        validFeatureCreateRequest(
                            "feature1",
                            FeatureFlagType.STRING,
                            "default1",
                            "Feature 1",
                        ),
                        validFeatureCreateRequest(
                            "feature2",
                            FeatureFlagType.BOOLEAN,
                            "false",
                            "Feature 2",
                        ),
                        validFeatureCreateRequest(
                            "feature3",
                            FeatureFlagType.NUMBER,
                            "42",
                            "Feature 3",
                        ),
                    )
                } else {
                    features.toList()
                },
        )

    // Tag Requests
    fun validTagCreateRequest(
        tagName: String = "test_tag",
        description: String? = "Test tag description",
    ): TagCreateRequest =
        TagCreateRequest(
            tagName = tagName,
            description = description,
        )

    fun validTagUpdateRequest(description: String? = "Updated tag description"): TagUpdateRequest =
        TagUpdateRequest(
            description = description,
        )

    // Feature Flag Responses
    fun createFeatureResponse(
        id: UUID = UUID.randomUUID(),
        featureKey: String = "test_feature",
        featureType: FeatureFlagType = FeatureFlagType.STRING,
        defaultValue: String = "default_value",
        description: String? = "Test feature",
        isActive: Boolean = true,
        tags: Set<TagResponse> = emptySet(),
    ): FeatureFlagResponse =
        FeatureFlagResponse(
            id = id,
            featureKey = featureKey,
            featureType = featureType,
            featureTypeMetadata = null,
            defaultValue = defaultValue,
            description = description,
            isActive = isActive,
            tags = tags,
            createdAt = ZonedDateTime.now(),
            updatedAt = ZonedDateTime.now(),
        )

    fun createFeatureBulkCreateResponse(vararg results: BulkCreateItemResult): FeatureBulkCreateResponse =
        FeatureBulkCreateResponse(results.toList())

    fun createBulkCreateSuccess(
        index: Int,
        feature: FeatureFlagResponse = createFeatureResponse(),
    ): BulkCreateItemResult.Success = BulkCreateItemResult.Success(index = index, feature = feature)

    fun createBulkCreateError(
        index: Int,
        errorCode: String = "VALIDATION_ERROR",
        message: String = "Invalid feature configuration",
    ): BulkCreateItemResult.Error = BulkCreateItemResult.Error(index = index, errorCode = errorCode, message = message)

    // Tag Responses
    fun createTagResponse(
        id: UUID = UUID.randomUUID(),
        tagName: String = "test_tag",
        description: String? = "Test tag description",
    ): TagResponse =
        TagResponse(
            id = id,
            tagName = tagName,
            description = description,
            createdAt = ZonedDateTime.now(),
        )

    // Entities (for service tests)
    fun createFeatureEntity(
        id: UUID = UUID.randomUUID(),
        featureKey: String = "test_feature",
        featureType: FeatureFlagType = FeatureFlagType.STRING,
        defaultValue: String = "default_value",
        description: String? = "Test feature",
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

    fun createTagEntity(
        id: UUID = UUID.randomUUID(),
        tagName: String = "test_tag",
        description: String? = "Test tag description",
    ): FeatureTagEntity =
        FeatureTagEntity(
            id = id,
            tagName = tagName,
            description = description,
            createdAt = ZonedDateTime.now(),
        )

    data class BulkCreateFailure(
        val index: Int,
        val featureKey: String?,
        val errors: List<String>,
    )
}
