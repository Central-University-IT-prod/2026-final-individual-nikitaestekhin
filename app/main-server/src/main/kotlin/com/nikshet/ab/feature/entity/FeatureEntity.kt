package com.nikshet.ab.feature.entity

import com.fasterxml.jackson.databind.ObjectMapper
import com.nikshet.ab.feature.domain.FeatureFlag
import com.nikshet.ab.feature.domain.FeatureFlagType
import com.nikshet.ab.feature.domain.FeatureTypeMetadata
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.JoinTable
import jakarta.persistence.ManyToMany
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.ZonedDateTime
import java.util.UUID

@Entity
@Table(name = "features")
data class FeatureEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @Column(name = "feature_key", nullable = false, unique = true, length = 255)
    var featureKey: String,
    @Enumerated(EnumType.STRING)
    @Column(name = "feature_type", nullable = false)
    var featureType: FeatureFlagType,
    @Column(name = "default_value", nullable = false, length = 1000)
    var defaultValue: String,
    @Column(name = "feature_type_metadata")
    var featureTypeMetadata: String? = null,
    @Column(name = "description", length = 1000)
    var description: String? = null,
    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
    @ManyToMany
    @JoinTable(
        name = "feature_flag_tags",
        joinColumns = [JoinColumn(name = "flag_id")],
        inverseJoinColumns = [JoinColumn(name = "tag_id")],
    )
    var tags: MutableSet<FeatureTagEntity> = mutableSetOf(),
) {
    fun toDomain(): FeatureFlag {
        val metadataObj = parseMetadata(featureTypeMetadata)
        val tagNames = tags.map { it.tagName }.toSet()

        return FeatureFlag(
            id = id!!,
            featureKey = featureKey,
            featureType = featureType,
            defaultValue = defaultValue,
            featureTypeMetadata = metadataObj,
            description = description,
            isActive = isActive,
            tags = tagNames,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    companion object {
        val objectMapper = ObjectMapper()

        fun fromDomain(domain: FeatureFlag): FeatureEntity =
            FeatureEntity(
                id = domain.id,
                featureKey = domain.featureKey,
                featureType = domain.featureType,
                defaultValue = domain.defaultValue,
                featureTypeMetadata = serializeMetadata(domain.featureTypeMetadata),
                description = domain.description,
                isActive = domain.isActive,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt,
            )

        fun serializeMetadata(metadata: FeatureTypeMetadata?): String? {
            if (metadata == null) return null
            return objectMapper.writeValueAsString(metadata)
        }

        private fun parseMetadata(json: String?): FeatureTypeMetadata? {
            if (json == null) return null
            return try {
                objectMapper.readValue(json, FeatureTypeMetadata::class.java)
            } catch (e: Exception) {
                null
            }
        }
    }
}
