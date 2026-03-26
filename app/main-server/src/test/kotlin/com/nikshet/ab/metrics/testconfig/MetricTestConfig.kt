package com.nikshet.ab.metrics.testconfig

import com.nikshet.ab.metrics.service.MetricsService
import io.mockk.mockk
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean

@TestConfiguration
class MetricTestConfig {
    @Bean
    fun metricsServiceTest(): MetricsService = mockk(relaxed = true)
}
