package com.nikshet.ab.experiment.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.metrics.repository.MetricRepository
import org.springframework.stereotype.Service
import java.util.*

@Service
class MetricMetadataService(
    private val metricCatalogRepository: MetricRepository,
) {
    fun getCompiledMetric(metricId: UUID): String? =
        metricCatalogRepository
            .findById(metricId)
            .map { it.compiledAst }
            .orElse(null)

    fun getMetricName(metricId: UUID): String? =
        metricCatalogRepository
            .findById(metricId)
            .map { it.metricKey }
            .orElse(null)

    fun metricExists(metricId: UUID): Boolean = metricCatalogRepository.existsById(metricId)

    fun validateMetricIds(metricIds: List<UUID>) {
        val invalidMetrics = metricIds.filter { !metricExists(it) }
        if (invalidMetrics.isNotEmpty()) {
            throw EntityNotFoundException(
                "Metrics not found: ${invalidMetrics.joinToString(", ")}",
            )
        }
    }
}
