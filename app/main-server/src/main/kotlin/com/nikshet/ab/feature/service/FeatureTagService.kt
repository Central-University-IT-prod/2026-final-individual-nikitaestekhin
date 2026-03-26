package com.nikshet.ab.feature.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.feature.dto.request.TagCreateRequest
import com.nikshet.ab.feature.dto.request.TagUpdateRequest
import com.nikshet.ab.feature.dto.response.TagResponse
import com.nikshet.ab.feature.entity.FeatureTagEntity
import com.nikshet.ab.feature.exception.TagAlreadyExists
import com.nikshet.ab.feature.repository.FeatureTagRepository
import jakarta.validation.Valid
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class FeatureTagService(
    private val featureTagRepository: FeatureTagRepository,
) {
    private val logger: Logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun getAllTags(pageable: Pageable): Page<TagResponse> {
        logger.info("Fetching all tags")

        val page = featureTagRepository.findAll(pageable)

        logger.info("Found {} tags", page.totalElements)

        return page.map { it.toResponse() }
    }

    @Transactional(readOnly = true)
    fun getTagById(id: UUID): TagResponse {
        logger.info("Fetching tag by ID: {}", id)

        val entity =
            featureTagRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Tag with id '$id' not found") }

        logger.info("Tag found: {}", entity.tagName)

        return entity.toResponse()
    }

    @Transactional(readOnly = true)
    fun getTagByName(tagName: String): TagResponse {
        logger.info("Fetching tag by name: {}", tagName)

        val entity =
            featureTagRepository.findByTagName(tagName)
                ?: throw EntityNotFoundException("Tag with name '$tagName' not found")

        logger.info("Tag found with ID: {}", entity.id)

        return entity.toResponse()
    }

    @Transactional
    fun createTag(
        @Valid request: TagCreateRequest,
    ): TagResponse {
        logger.info("Creating new tag: {}", request.tagName)

        if (featureTagRepository.existsByTagName(request.tagName)) {
            logger.warn("Tag with name '{}' already exists", request.tagName)
            throw TagAlreadyExists("Tag with name '${request.tagName}' already exists")
        }

        val entity =
            FeatureTagEntity(
                tagName = request.tagName,
                description = request.description,
            )

        val savedEntity = featureTagRepository.save(entity)
        logger.info("Tag created successfully with ID: {}", savedEntity.id)
        return savedEntity.toResponse()
    }

    @Transactional
    fun bulkCreateTags(requests: List<@Valid TagCreateRequest>): List<TagResponse> {
        if (requests.isEmpty()) {
            return emptyList()
        }

        logger.info("Bulk creating {} tags", requests.size)

        val tagNames = requests.map { it.tagName }.toSet()

        if (tagNames.size != requests.size) {
            val duplicateInBatch =
                requests
                    .groupingBy { it.tagName }
                    .eachCount()
                    .filterValues { it > 1 }
                    .keys
                    .firstOrNull()
            if (duplicateInBatch != null) {
                logger.warn("Duplicate tag name in batch: '{}'", duplicateInBatch)
                throw TagAlreadyExists("Duplicate tag name in request: '$duplicateInBatch'")
            }
        }

        val existingTags = featureTagRepository.findByTagNameIn(tagNames)
        if (existingTags.isNotEmpty()) {
            val existingName = existingTags.first().tagName
            logger.warn("Tag(s) already exist in database, e.g.: '{}'", existingName)
            throw TagAlreadyExists("Tag with name '$existingName' already exists")
        }

        val entities =
            requests.map { req ->
                FeatureTagEntity(
                    tagName = req.tagName,
                    description = req.description,
                )
            }

        val savedEntities = featureTagRepository.saveAll(entities)

        logger.info("Successfully bulk-created {} tags", savedEntities.size)
        return savedEntities.map { it.toResponse() }
    }

    @Transactional
    fun updateTag(
        id: UUID,
        @Valid request: TagUpdateRequest,
    ): TagResponse {
        logger.info("Updating tag with ID: {}", id)

        val entity =
            featureTagRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Tag with id '$id' not found") }

        logger.debug("Tag found: {}", entity.tagName)

        request.description?.let {
            logger.debug("Updating description for tag '{}'", entity.tagName)
            entity.description = it
        }

        val updatedEntity = featureTagRepository.save(entity)

        logger.info("Tag updated successfully: {}", entity.tagName)

        return updatedEntity.toResponse()
    }

    @Transactional
    fun deleteTag(id: UUID) {
        logger.info("Deleting tag with ID: {}", id)

        if (!featureTagRepository.existsById(id)) {
            logger.warn("Tag with id '{}' not found for deletion", id)
            throw EntityNotFoundException("Tag with id '$id' not found")
        }

        featureTagRepository.deleteById(id)

        logger.info("Tag deleted successfully: {}", id)
    }
}

fun FeatureTagEntity.toResponse(): TagResponse =
    TagResponse(
        id = this.id!!,
        tagName = this.tagName,
        description = this.description,
        createdAt = this.createdAt,
    )
