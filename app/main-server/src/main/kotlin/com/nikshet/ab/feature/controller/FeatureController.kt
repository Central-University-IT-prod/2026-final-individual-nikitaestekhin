package com.nikshet.ab.feature.controller

import com.nikshet.ab.feature.dto.request.FeatureBulkCreateRequest
import com.nikshet.ab.feature.dto.request.FeatureCreateRequest
import com.nikshet.ab.feature.dto.request.FeatureUpdateRequest
import com.nikshet.ab.feature.dto.response.FeatureBulkCreateResponse
import com.nikshet.ab.feature.dto.response.FeatureFlagResponse
import com.nikshet.ab.feature.service.FeatureService
import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/api/v1/features")
class FeatureController(
    private val featureService: FeatureService,
) {
    @GetMapping
    fun getAllFeatures(
        @RequestParam(required = false) featureKey: String?,
        @RequestParam(required = false) featureType: String?,
        @RequestParam(required = false) isActive: Boolean?,
        @RequestParam(required = false) tagName: String?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): Page<FeatureFlagResponse> {
        val type =
            featureType?.let {
                com.nikshet.ab.feature.domain.FeatureFlagType
                    .valueOf(it.uppercase())
            }
        val page = featureService.getAllFeatures(featureKey, type, isActive, tagName, pageable)
        return page
    }

    @GetMapping("/{id}")
    fun getFeatureById(
        @PathVariable id: UUID,
    ): FeatureFlagResponse {
        val feature = featureService.getFeatureById(id)
        return feature
    }

    @GetMapping("/key/{featureKey}")
    fun getFeatureByKey(
        @PathVariable featureKey: String,
    ): FeatureFlagResponse {
        val feature = featureService.getFeatureByKey(featureKey)
        return feature
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun createFeature(
        @Valid @RequestBody request: FeatureCreateRequest,
    ): FeatureFlagResponse {
        val feature = featureService.createFeature(request)
        return feature
    }

    @PostMapping("/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun bulkCreateFeatures(
        @Valid @RequestBody request: FeatureBulkCreateRequest,
    ): FeatureBulkCreateResponse {
        val response = featureService.bulkCreateFeatures(request)
        return response
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun updateFeature(
        @PathVariable id: UUID,
        @Valid @RequestBody request: FeatureUpdateRequest,
    ): ResponseEntity<FeatureFlagResponse> {
        val feature = featureService.updateFeature(id, request)
        return ResponseEntity.ok(feature)
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteFeature(
        @PathVariable id: UUID,
    ) {
        featureService.deleteFeature(id)
    }
}
