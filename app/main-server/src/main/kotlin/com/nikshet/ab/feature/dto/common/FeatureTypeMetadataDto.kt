package com.nikshet.ab.feature.dto.common

import com.nikshet.ab.feature.domain.FeatureTypeMetadata
import jakarta.validation.constraints.Size

class FeatureTypeMetadataDto(
    @field:Size(min = 1, max = 100, message = "Enums should have between 1 and 100 value")
    val enumValues: List<
        @Size(
            min = 2,
            max = 256,
            message = "Enums names should have size between 2 and 256 characters",
        )
        String,
    >? = null,
) {
    fun toDomain(): FeatureTypeMetadata = FeatureTypeMetadata(enumValues = this.enumValues)
}
