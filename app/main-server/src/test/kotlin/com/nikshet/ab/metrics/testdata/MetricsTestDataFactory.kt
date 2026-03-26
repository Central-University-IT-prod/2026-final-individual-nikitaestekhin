package com.nikshet.ab.metrics.testdata

import com.nikshet.ab.metrics.domain.CreateMetricCommand
import com.nikshet.ab.metrics.domain.MetricDomain
import com.nikshet.ab.metrics.dto.request.MetricCreateRequest
import com.nikshet.ab.metrics.dto.request.MetricUpdateRequest
import java.time.ZonedDateTime
import java.util.*

object MetricsTestDataFactory {
    fun validMetricCreateRequest(
        metricKey: String = "conversion_rate",
        description: String? = "User conversion rate metric",
        dslExpression: String = "count(event='purchase') / count(event='visit')",
    ): MetricCreateRequest =
        MetricCreateRequest(
            metricKey = metricKey,
            description = description,
            dslExpression = dslExpression,
        )

    fun validMetricUpdateRequest(
        description: String? = "Updated description",
        isActive: Boolean? = true,
    ): MetricUpdateRequest =
        MetricUpdateRequest(
            description = description,
            isActive = isActive,
        )

    fun validCreateMetricCommand(
        metricKey: String = "revenue_metric",
        description: String? = "Revenue tracking",
        dslExpression: String = "sum(amount)",
    ): CreateMetricCommand =
        CreateMetricCommand(
            metricKey = metricKey,
            description = description,
            dslExpression = dslExpression,
        )

    fun createMetricDomain(
        id: UUID = UUID.randomUUID(),
        metricKey: String = "domain_metric",
        description: String? = "Domain metric",
        dslExpression: String = "original dsl",
        compiledAst: String = "{\"ast\":\"value\"}",
        isActive: Boolean = true,
    ): MetricDomain =
        MetricDomain(
            id = id,
            metricKey = metricKey,
            description = description,
            dslExpression = dslExpression,
            compiledAst = compiledAst,
            isActive = isActive,
            createdAt = ZonedDateTime.now(),
            updatedAt = ZonedDateTime.now(),
        )
}
