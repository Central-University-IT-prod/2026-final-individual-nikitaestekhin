package com.nikshet.ab.event.testconfig

import com.nikshet.ab.event.repository.EventTypeRepository
import com.nikshet.ab.event.service.EventTypeService
import com.nikshet.ab.proto.SchemaValidationServiceGrpc
import io.mockk.mockk
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary

@Configuration
class EventTypeTestConfig {
    @Bean
    @Primary
    fun eventTypeRepository(): EventTypeRepository = mockk(relaxed = true)

    @Bean
    @Primary
    fun schemaValidationServiceStub(): SchemaValidationServiceGrpc.SchemaValidationServiceBlockingStub = mockk(relaxed = true)

    @Bean
    @Primary
    fun eventTypeService(): EventTypeService = mockk(relaxed = true)
}
