package com.nikshet.ab.feature.testconfig

import com.nikshet.ab.feature.service.FeatureService
import com.nikshet.ab.feature.service.FeatureTagService
import io.mockk.mockk
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean

@TestConfiguration
class FeatureTestConfig {
    @Bean
    fun featureService(): FeatureService = mockk(relaxed = true)

    @Bean
    fun featureTagService(): FeatureTagService = mockk(relaxed = true)
}
