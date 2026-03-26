package com.nikshet.ab.experiment.service

import com.nikshet.ab.experiment.dto.request.BucketUnit
import com.nikshet.ab.proto.DslServiceGrpc
import com.nikshet.ab.proto.MetricServiceProto
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.ZonedDateTime
import java.util.*

@Service
class DslCompilationService(
    private val stub: DslServiceGrpc.DslServiceBlockingStub,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun compileTargeting(dslExpression: String?): CompileResult {
        if (dslExpression.isNullOrBlank()) {
            logger.trace("Skipping targeting compilation: expression is empty")
            return CompileResult(success = true, compiledBase64 = null)
        }

        return try {
            val request =
                MetricServiceProto.CompileRequest
                    .newBuilder()
                    .setDslExpression(dslExpression)
                    .build()

            val response = stub.compileTargeting(request)

            if (response.status == MetricServiceProto.MetricOperationStatus.SUCCESS) {
                logger.trace("Targeting DSL compiled successfully")
                CompileResult(
                    success = true,
                    compiledBase64 = response.compiledBase64,
                    errors = emptyList(),
                )
            } else {
                logger.warn("Targeting DSL compilation failed: status={}", response.status)
                CompileResult(
                    success = false,
                    compiledBase64 = null,
                    errors = response.errorsList.map { "${it.code}: ${it.message}" },
                )
            }
        } catch (e: Exception) {
            logger.error("Targeting DSL compilation failed due to system error", e)
            CompileResult(
                success = false,
                compiledBase64 = null,
                errors = listOf("gRPC error: ${e.message}"),
            )
        }
    }

    fun compileGuardrail(dslExpression: String?): CompileResult {
        if (dslExpression.isNullOrBlank()) {
            logger.trace("Skipping guardrail compilation: expression is empty")
            return CompileResult(success = true, compiledBase64 = null)
        }

        return try {
            val request =
                MetricServiceProto.CompileRequest
                    .newBuilder()
                    .setDslExpression(dslExpression)
                    .build()

            val response = stub.compileGuardrail(request)

            if (response.status == MetricServiceProto.MetricOperationStatus.SUCCESS) {
                logger.trace("Guardrail DSL compiled successfully")
                CompileResult(
                    success = true,
                    compiledBase64 = response.compiledBase64,
                    errors = emptyList(),
                )
            } else {
                logger.warn("Guardrail DSL compilation failed: status={}", response.status)
                CompileResult(
                    success = false,
                    compiledBase64 = null,
                    errors = response.errorsList.map { "${it.code}: ${it.message}" },
                )
            }
        } catch (e: Exception) {
            logger.error("Guardrail DSL compilation failed due to system error", e)
            CompileResult(
                success = false,
                compiledBase64 = null,
                errors = listOf("gRPC error: ${e.message}"),
            )
        }
    }

    fun calculateMetric(
        compiledMetric: String,
        experimentId: UUID,
        variantIds: List<UUID>,
        experimentStartTime: ZonedDateTime,
        experimentEndTime: ZonedDateTime,
    ): MetricServiceProto.CalculateMetricResponse {
        logger.trace("Calculating metric for experiment {}", experimentId)

        val requestBuilder =
            MetricServiceProto.CalculateMetricRequest
                .newBuilder()
                .setMetric(compiledMetric)
                .setExperimentId(experimentId.toString())
                .setTimeRange(
                    MetricServiceProto.TimeRange
                        .newBuilder()
                        .setStartUnixMs(experimentStartTime.toInstant().toEpochMilli())
                        .setEndUnixMs(experimentEndTime.toInstant().toEpochMilli()),
                )

        variantIds.forEach {
            requestBuilder.addVariantIds(it.toString())
        }

        val response = stub.calculateMetric(requestBuilder.build())
        logger.trace("Metric calculated for experiment {}", experimentId)
        return response
    }

    fun calculateMetricPlot(
        compiledMetricBase64: String,
        experimentId: UUID,
        variantIds: List<String>,
        startTime: ZonedDateTime,
        endTime: ZonedDateTime,
        bucketUnit: BucketUnit,
        bucketValue: Int,
    ): MetricServiceProto.CalculatePlotResponse {
        logger.trace("Calculating metric plot for experiment {}", experimentId)

        val request =
            MetricServiceProto.CalculatePlotRequest
                .newBuilder()
                .setCompiledMetricBase64(compiledMetricBase64)
                .setExperimentId(experimentId.toString())
                .addAllVariantIds(variantIds)
                .setTimeRange(
                    MetricServiceProto.TimeRange
                        .newBuilder()
                        .setStartUnixMs(startTime.toInstant().toEpochMilli())
                        .setEndUnixMs(endTime.toInstant().toEpochMilli())
                        .build(),
                ).setBucket(
                    MetricServiceProto.TimeBucket
                        .newBuilder()
                        .setUnit(MetricServiceProto.BucketUnit.valueOf(bucketUnit.name))
                        .setValue(bucketValue)
                        .build(),
                ).build()

        val response = stub.calculatePlot(request)
        logger.trace("Metric plot calculated for experiment {}", experimentId)
        return response
    }
}

data class CompileResult(
    val success: Boolean,
    val compiledBase64: String?,
    val errors: List<String> = emptyList(),
)
