package com.nikshet.ab.exportmetric.service

import com.nikshet.ab.experiment.repository.ExperimentRepository
import org.springframework.stereotype.Service

@Service
class MetricExportService(
    private val experimentRepository: ExperimentRepository,
) {
    fun getActiveExperimentsMetrics(): String {
        val count = experimentRepository.countActiveExperiments()

        return """
            # HELP ab_experiments_active_total Number of active experiments (RUNNING or PAUSED)
            # TYPE ab_experiments_active_total gauge
            ab_experiments_active_total $count
            """.trimIndent()
    }
}
