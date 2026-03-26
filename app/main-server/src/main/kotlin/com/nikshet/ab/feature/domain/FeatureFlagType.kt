package com.nikshet.ab.feature.domain

enum class FeatureFlagType {
    STRING,
    NUMBER,
    BOOLEAN,
    ENUM,
    ;

    fun validateValue(
        value: String,
        metadata: FeatureTypeMetadata?,
    ): Boolean {
        return when (this) {
            STRING -> value.isNotBlank()
            NUMBER -> value.toDoubleOrNull() != null
            BOOLEAN -> value == "true" || value == "false"
            ENUM -> {
                val enumValues = metadata?.enumValues ?: return false
                value in enumValues
            }
        }
    }
}
