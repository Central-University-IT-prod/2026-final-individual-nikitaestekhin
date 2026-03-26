package com.nikshet.ab.feature.dto.response

import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

sealed class BulkCreateItemResult {
    @get:JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @get:JsonSubTypes(
        JsonSubTypes.Type(value = Success::class, name = "success"),
        JsonSubTypes.Type(value = Error::class, name = "error"),
    )
    abstract val index: Int

    data class Success(
        @JsonProperty override val index: Int,
        val feature: FeatureFlagResponse,
    ) : BulkCreateItemResult()

    data class Error(
        @JsonProperty override val index: Int,
        val errorCode: String,
        val message: String,
    ) : BulkCreateItemResult()
}

data class FeatureBulkCreateResponse(
    val results: List<BulkCreateItemResult>,
)
