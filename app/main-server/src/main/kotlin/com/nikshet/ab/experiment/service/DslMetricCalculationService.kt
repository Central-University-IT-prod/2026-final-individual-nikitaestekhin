package com.nikshet.ab.experiment.service

import com.nikshet.ab.experiment.domain.ExperimentMetricResult
import com.nikshet.ab.experiment.domain.Variant
import com.nikshet.ab.proto.MetricServiceProto
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.ZonedDateTime
import java.util.*

@Service
class DslMetricCalculationService(
    private val dslClient: DslCompilationService,
    private val metricMetadataService: MetricMetadataService,
) {
    private val logger: Logger = LoggerFactory.getLogger(javaClass)

    fun calculateExperimentMetrics(
        experimentId: UUID,
        experimentVersionId: UUID,
        metricIds: List<UUID>,
        variants: List<Variant>,
        experimentStartTime: ZonedDateTime,
        experimentEndTime: ZonedDateTime,
    ): List<ExperimentMetricResult> {
        logger.info(
            "Calculating metrics for experiment={} version={} metrics={} timeRange=[{} - {}]",
            experimentId,
            experimentVersionId,
            metricIds.size,
            experimentStartTime,
            experimentEndTime,
        )

        val results = mutableListOf<ExperimentMetricResult>()
        val variantIds = variants.map { it.id!! }

        for (metricId in metricIds) {
            try {
                val compiledMetric =
                    metricMetadataService.getCompiledMetric(metricId)
                        ?: throw IllegalStateException("Compiled metric not found for metricId=$metricId")

                val metricResponse =
                    dslClient.calculateMetric(
                        compiledMetric = compiledMetric,
                        experimentId = experimentId,
                        variantIds = variantIds,
                        experimentStartTime = experimentStartTime,
                        experimentEndTime = experimentEndTime,
                    )

                if (metricResponse.status == MetricServiceProto.MetricOperationStatus.SUCCESS) {
                    for (variantResult in metricResponse.variantResultsList) {
                        val variant = variants.find { it.id == UUID.fromString(variantResult.variantId) }
                        if (variant != null) {
                            results +=
                                ExperimentMetricResult(
                                    experimentVersionId = experimentVersionId,
                                    metricId = metricId,
                                    metricName = metricMetadataService.getMetricName(metricId) ?: "Unknown",
                                    variantId = variant.id!!,
                                    variantName = variant.name,
                                    metricValue = variantResult.value,
                                    errorMessage = variantResult.error.takeIf { it.isNotBlank() },
                                )
                        }
                    }

                    logger.debug(
                        "Metric {} calculated successfully with {} variant results",
                        metricId,
                        metricResponse.variantResultsList.size,
                    )
                } else {
                    for (variant in variants) {
                        results +=
                            ExperimentMetricResult(
                                experimentVersionId = experimentVersionId,
                                metricId = metricId,
                                metricName = metricMetadataService.getMetricName(metricId) ?: "Unknown",
                                variantId = variant.id!!,
                                variantName = variant.name,
                                metricValue = 0.0,
                                errorMessage = "DSL calculation failed: ${metricResponse.status}",
                            )
                    }
                }
            } catch (e: Exception) {
                logger.error("Failed to calculate metric {} for experiment {}", metricId, experimentId, e)
                for (variant in variants) {
                    results +=
                        ExperimentMetricResult(
                            experimentVersionId = experimentVersionId,
                            metricId = metricId,
                            metricName = "Unknown",
                            variantId = variant.id!!,
                            variantName = variant.name,
                            metricValue = 0.0,
                            errorMessage = e.message,
                        )
                }
            }
        }

        logger.info("Calculated {} metric results for experiment {}", results.size, experimentId)
        return results
    }
}
