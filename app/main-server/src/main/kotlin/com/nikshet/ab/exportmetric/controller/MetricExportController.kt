package com.nikshet.ab.exportmetric.controller

import com.nikshet.ab.exportmetric.service.MetricExportService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/metrics-export")
class MetricExportController(
    private val metricExportService: MetricExportService,
) {
    @GetMapping
    fun getMetrics(): String = metricExportService.getActiveExperimentsMetrics()
}
