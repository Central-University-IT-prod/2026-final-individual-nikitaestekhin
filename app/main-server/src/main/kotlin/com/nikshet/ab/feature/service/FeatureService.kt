package com.nikshet.ab.feature.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.feature.domain.FeatureFlag
import com.nikshet.ab.feature.domain.FeatureFlagType
import com.nikshet.ab.feature.dto.request.FeatureBulkCreateRequest
import com.nikshet.ab.feature.dto.request.FeatureCreateRequest
import com.nikshet.ab.feature.dto.request.FeatureUpdateRequest
import com.nikshet.ab.feature.dto.response.BulkCreateItemResult
import com.nikshet.ab.feature.dto.response.FeatureBulkCreateResponse
import com.nikshet.ab.feature.dto.response.FeatureFlagResponse
import com.nikshet.ab.feature.dto.response.TagResponse
import com.nikshet.ab.feature.entity.FeatureEntity
import com.nikshet.ab.feature.entity.FeatureTagEntity
import com.nikshet.ab.feature.repository.FeatureRepository
import com.nikshet.ab.feature.repository.FeatureTagRepository
import jakarta.validation.Valid
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.ZonedDateTime
import java.util.*

@Service
class FeatureService(
    private val featureRepository: FeatureRepository,
    private val featureTagRepository: FeatureTagRepository,
) {
    private val logger: Logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun getAllFeatures(
        featureKey: String?,
        featureType: FeatureFlagType?,
        isActive: Boolean?,
        tagName: String?,
        pageable: Pageable,
    ): Page<FeatureFlagResponse> {
        logger.info(
            "Fetching all feature flags with filters: featureKey={}, featureType={}, isActive={}, tagName={}",
            featureKey,
            featureType,
            isActive,
            tagName,
        )

        val page =
            featureRepository.findAllWithFilters(
                featureKey,
                featureType,
                isActive,
                tagName,
                pageable,
            )

        logger.info("Found {} feature flags matching criteria.", page.totalElements)

        return page.map { it.toDomain().toResponse() }
    }

    @Transactional(readOnly = true)
    fun getFeatureById(id: UUID): FeatureFlagResponse {
        logger.info("Fetching feature flag by ID: {}", id)

        val entity =
            featureRepository.findByIdOrNull(id)
                ?: throw EntityNotFoundException("Feature flag with id '$id' not found")

        logger.info("Feature flag found: {}", entity.featureKey)

        return entity.toDomain().toResponse()
    }

    @Transactional(readOnly = true)
    fun getFeatureByKey(featureKey: String): FeatureFlagResponse {
        logger.info("Fetching feature flag by key: {}", featureKey)

        val entity =
            featureRepository.findByFeatureKey(featureKey)
                ?: throw EntityNotFoundException("Feature flag with key '$featureKey' not found")

        logger.info("Feature flag found with ID: {}", entity.id)

        return entity.toDomain().toResponse()
    }

    @Transactional
    fun createFeature(
        @Valid request: FeatureCreateRequest,
    ): FeatureFlagResponse {
        logger.info("Creating new feature flag: {}", request.featureKey)

        if (featureRepository.existsByFeatureKey(request.featureKey)) {
            logger.warn("Feature flag with key '{}' already exists.", request.featureKey)
            throw ServiceException("Feature flag with key '${request.featureKey}' already exists", HttpStatus.CONFLICT)
        }

        if (!request.featureType.validateValue(
                request.defaultValue,
                request.featureTypeMetadata.toDomain(),
            )
        ) {
            logger.warn("Invalid default value for feature flag '{}'", request.featureKey)
            throw ServiceException("Invalid default value for feature type ${request.featureType}", HttpStatus.BAD_REQUEST)
        }

        val entity =
            FeatureEntity(
                featureKey = request.featureKey,
                featureType = request.featureType,
                defaultValue = request.defaultValue,
                featureTypeMetadata =
                    FeatureEntity.serializeMetadata(
                        request.featureTypeMetadata.toDomain(),
                    ),
                description = request.description,
                isActive = true,
            )

        if (!request.tags.isNullOrEmpty()) {
            val tagEntities =
                request.tags
                    .map { tagName ->
                        featureTagRepository.findByTagName(tagName)
                            ?: FeatureTagEntity(tagName = tagName)
                    }.toMutableSet()
            entity.tags = tagEntities
        }

        val savedEntity = featureRepository.save(entity)

        logger.info("Feature flag created successfully with ID: {}", savedEntity.id)

        return savedEntity.toDomain().toResponse()
    }

    @Transactional
    fun bulkCreateFeatures(
        @Valid request: FeatureBulkCreateRequest,
    ): FeatureBulkCreateResponse {
        logger.info("Bulk creating {} feature flags", request.features.size)

        val allTagNames =
            request.features
                .asSequence()
                .flatMap { it.tags?.asSequence() ?: emptySequence() }
                .distinct()
                .toList()

        val existingTags =
            if (allTagNames.isNotEmpty()) {
                featureTagRepository
                    .findAllByTagNameIn(allTagNames)
                    .associateBy { it.tagName }
            } else {
                emptyMap()
            }

        val results = mutableListOf<BulkCreateItemResult>()

        for ((index, featureReq) in request.features.withIndex()) {
            try {
                if (featureRepository.existsByFeatureKey(featureReq.featureKey)) {
                    results +=
                        BulkCreateItemResult.Error(
                            index = index,
                            errorCode = "DUPLICATE_FEATURE_KEY",
                            message = "Feature flag with key '${featureReq.featureKey}' already exists",
                        )
                    continue
                }

                if (!featureReq.featureType.validateValue(
                        featureReq.defaultValue,
                        featureReq.featureTypeMetadata.toDomain(),
                    )
                ) {
                    results +=
                        BulkCreateItemResult.Error(
                            index = index,
                            errorCode = "INVALID_DEFAULT_VALUE",
                            message = "Invalid value '${featureReq.defaultValue}' for type ${featureReq.featureType}",
                        )
                    continue
                }

                val unresolvedTags = mutableListOf<String>()
                val resolvedTagEntities = mutableListOf<FeatureTagEntity>()

                featureReq.tags?.forEach { tagName ->
                    val tagEntity = existingTags[tagName]
                    if (tagEntity == null) {
                        unresolvedTags.add(tagName)
                    } else {
                        resolvedTagEntities.add(tagEntity)
                    }
                }

                if (unresolvedTags.isNotEmpty()) {
                    results +=
                        BulkCreateItemResult.Error(
                            index = index,
                            errorCode = "TAG_NOT_FOUND",
                            message = "Tags not found: ${unresolvedTags.joinToString(", ")}",
                        )
                    continue
                }

                val entity =
                    FeatureEntity(
                        featureKey = featureReq.featureKey,
                        featureType = featureReq.featureType,
                        defaultValue = featureReq.defaultValue,
                        featureTypeMetadata =
                            FeatureEntity.serializeMetadata(
                                featureReq.featureTypeMetadata.toDomain(),
                            ),
                        description = featureReq.description,
                        isActive = true,
                        tags = resolvedTagEntities.toMutableSet(),
                    )

                val saved = featureRepository.save(entity)
                val response = saved.toDomain().toResponse()

                results += BulkCreateItemResult.Success(index = index, feature = response)
            } catch (e: Exception) {
                logger.error("Unexpected error processing feature at index $index", e)
                results +=
                    BulkCreateItemResult.Error(
                        index = index,
                        errorCode = "INTERNAL_ERROR",
                        message = "Internal error: ${e.message ?: "unknown"}",
                    )
            }
        }

        val successCount = results.count { it is BulkCreateItemResult.Success }
        val errorCount = results.size - successCount
        logger.info("Bulk creation completed: $successCount succeeded, $errorCount failed")

        return FeatureBulkCreateResponse(results = results)
    }

    @Transactional
    fun updateFeature(
        id: UUID,
        @Valid request: FeatureUpdateRequest,
    ): FeatureFlagResponse {
        logger.info("Updating feature flag with ID: {}", id)

        val entity =
            featureRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Feature flag with id '$id' not found") }

        logger.debug("Feature flag found: {}", entity.featureKey)

        request.description?.let {
            logger.debug("Updating description for feature flag '{}'", entity.featureKey)
            entity.description = it
        }

        request.defaultValue?.let {
            if (!entity.featureType.validateValue(it, parseMetadata(entity.featureTypeMetadata))) {
                logger.warn("Invalid default value for feature flag '{}'", entity.featureKey)
                throw ServiceException("Invalid default value for feature type ${entity.featureType}", HttpStatus.BAD_REQUEST)
            }
            logger.debug("Updating default value for feature flag '{}'", entity.featureKey)
            entity.defaultValue = it
        }

        request.isActive?.let {
            logger.debug("Updating isActive status for feature flag '{}' to {}", entity.featureKey, it)
            entity.isActive = it
        }

        request.tags?.let { tagNames ->
            logger.debug("Updating tags for feature flag '{}'", entity.featureKey)
            val tagEntities =
                tagNames
                    .map { tagName ->
                        featureTagRepository.findByTagName(tagName)
                            ?: FeatureTagEntity(tagName = tagName)
                    }.toMutableSet()
            entity.tags = tagEntities
        }

        val updatedEntity = featureRepository.save(entity)

        logger.info("Feature flag updated successfully: {}", entity.featureKey)

        return updatedEntity.toDomain().toResponse()
    }

    @Transactional
    fun deleteFeature(id: UUID) {
        logger.info("Deleting feature flag with ID: {}", id)

        val entity = featureRepository.findByIdOrNull(id)

        if (entity == null) {
            logger.info("Feature flag with id '{}' not found for deletion", id)
            throw EntityNotFoundException("Feature flag with id '$id' not found")
        }

        entity.isActive = false

        featureRepository.save(entity)

        logger.info("Feature flag deleted successfully: {}", id)
    }

    private fun parseMetadata(json: String?): com.nikshet.ab.feature.domain.FeatureTypeMetadata? =
        if (json == null) {
            null
        } else {
            try {
                com.fasterxml.jackson.databind.ObjectMapper().readValue(
                    json,
                    com.nikshet.ab.feature.domain.FeatureTypeMetadata::class.java,
                )
            } catch (_: Exception) {
                null
            }
        }

    private fun FeatureFlag.toResponse(): FeatureFlagResponse =
        FeatureFlagResponse(
            id = this.id,
            featureKey = this.featureKey,
            featureType = this.featureType,
            featureTypeMetadata =
                this.featureTypeMetadata?.let { metadata ->
                    com.nikshet.ab.feature.dto.common.FeatureTypeMetadataDto(
                        enumValues = metadata.enumValues,
                    )
                },
            defaultValue = this.defaultValue,
            description = this.description,
            isActive = this.isActive,
            tags =
                this.tags
                    .map {
                        TagResponse(
                            id = UUID.randomUUID(),
                            tagName = it,
                            description = null,
                            createdAt = ZonedDateTime.now(),
                        )
                    }.toSet(),
            createdAt = this.createdAt,
            updatedAt = this.updatedAt,
        )
}
