package com.nikshet.ab.feature.controller

import com.nikshet.ab.feature.dto.request.TagCreateRequest
import com.nikshet.ab.feature.dto.request.TagUpdateRequest
import com.nikshet.ab.feature.dto.response.TagResponse
import com.nikshet.ab.feature.service.FeatureTagService
import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
@RequestMapping("/api/v1/feature-tags")
class FeatureTagController(
    private val featureTagService: FeatureTagService,
) {
    @GetMapping
    fun getAllTags(
        @PageableDefault(size = 50) pageable: Pageable,
    ): Page<TagResponse> {
        val page = featureTagService.getAllTags(pageable)
        return page
    }

    @GetMapping("/{id}")
    fun getTagById(
        @PathVariable id: UUID,
    ): TagResponse {
        val tag = featureTagService.getTagById(id)
        return tag
    }

    @GetMapping("/name/{tagName}")
    fun getTagByName(
        @PathVariable tagName: String,
    ): TagResponse {
        val tag = featureTagService.getTagByName(tagName)
        return tag
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun createTag(
        @Valid @RequestBody request: TagCreateRequest,
    ): TagResponse {
        val tag = featureTagService.createTag(request)
        return tag
    }

    @PostMapping("/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun bulkCreateTags(
        @Valid @RequestBody requests: List<TagCreateRequest>,
    ): List<TagResponse> = featureTagService.bulkCreateTags(requests)

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun updateTag(
        @PathVariable id: UUID,
        @Valid @RequestBody request: TagUpdateRequest,
    ): TagResponse {
        val tag = featureTagService.updateTag(id, request)
        return tag
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun deleteTag(
        @PathVariable id: UUID,
    ) {
        featureTagService.deleteTag(id)
    }
}
