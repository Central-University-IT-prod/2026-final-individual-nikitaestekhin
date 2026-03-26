package com.nikshet.ab.metrics.controller

import com.nikshet.ab.metrics.converter.toResponse
import com.nikshet.ab.metrics.domain.CreateMetricCommand
import com.nikshet.ab.metrics.domain.UpdateMetricCommand
import com.nikshet.ab.metrics.dto.request.MetricCreateRequest
import com.nikshet.ab.metrics.dto.request.MetricUpdateRequest
import com.nikshet.ab.metrics.dto.response.MetricResponse
import com.nikshet.ab.metrics.service.MetricsService
import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import java.util.*

@RestController
@RequestMapping("/api/v1/metrics")
class MetricsController(
    private val metricsService: MetricsService,
) {
    @GetMapping
    fun getAllMetrics(
        @RequestParam(required = false) metricKey: String?,
        @RequestParam(required = false) isActive: Boolean?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): Page<MetricResponse> {
        val page = metricsService.getAllMetrics(metricKey, isActive, pageable)
        return page.map { it.toResponse() }
    }

    @GetMapping("/{id}")
    fun getMetricById(
        @PathVariable id: UUID,
    ): MetricResponse {
        val domain = metricsService.getMetricById(id)
        return domain.toResponse()
    }

    @GetMapping("/key/{metricKey}")
    fun getMetricByKey(
        @PathVariable metricKey: String,
    ): MetricResponse {
        val domain = metricsService.getMetricByKey(metricKey)
        return domain.toResponse()
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun createMetric(
        @Valid @RequestBody request: MetricCreateRequest,
    ): MetricResponse {
        val command =
            CreateMetricCommand(
                metricKey = request.metricKey,
                description = request.description,
                dslExpression = request.dslExpression,
            )
        val domain = metricsService.createMetric(command)
        return domain.toResponse()
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    fun updateMetric(
        @PathVariable id: UUID,
        @Valid @RequestBody request: MetricUpdateRequest,
    ): ResponseEntity<MetricResponse> {
        val command =
            UpdateMetricCommand(
                id = id,
                description = request.description,
                isActive = request.isActive,
            )
        val domain = metricsService.updateMetric(command)
        return ResponseEntity.ok(domain.toResponse())
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('Admin', 'Experimenter')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteMetric(
        @PathVariable id: UUID,
    ) {
        metricsService.deleteMetric(id)
    }
}
