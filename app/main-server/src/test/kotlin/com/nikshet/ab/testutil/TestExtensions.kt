package com.nikshet.ab.testutil

import org.springframework.http.MediaType
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.nio.charset.StandardCharsets

object TestExtensions {
    val objectMapper = jacksonObjectMapper()

    fun MockHttpServletRequestBuilder.withJsonContent(obj: Any): MockHttpServletRequestBuilder =
        this
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(obj))
            .characterEncoding(StandardCharsets.UTF_8.name())

    fun ResultActions.andReturnJson(): String = andReturn().response.contentAsString
}
