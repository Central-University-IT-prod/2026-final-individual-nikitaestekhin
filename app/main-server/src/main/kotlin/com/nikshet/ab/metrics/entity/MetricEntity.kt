package com.nikshet.ab.metrics.entity

import com.nikshet.ab.metrics.domain.MetricDomain
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.ZonedDateTime
import java.util.UUID

@Entity
@Table(name = "metrics", indexes = [Index(name = "idx_metric_key", columnList = "metric_key")])
data class MetricEntity(
    @Id
    @Column(name = "id", columnDefinition = "uuid")
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    @Column(name = "metric_key", nullable = false, unique = true, length = 255)
    var metricKey: String,
    @Column(name = "description", length = 1000)
    var description: String? = null,
    @Column(name = "dsl_expression", nullable = false, columnDefinition = "text")
    var dslExpression: String,
    @Column(name = "compiled_ast", nullable = false, columnDefinition = "text")
    var compiledAst: String,
    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: ZonedDateTime = ZonedDateTime.now(),
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: ZonedDateTime = ZonedDateTime.now(),
) {
    fun toDomain(): MetricDomain =
        MetricDomain(
            id = requireNotNull(this.id) { "Metric ID cannot be null" },
            metricKey = this.metricKey,
            description = this.description,
            dslExpression = this.dslExpression,
            compiledAst = this.compiledAst,
            isActive = this.isActive,
            createdAt = this.createdAt,
            updatedAt = this.updatedAt,
        )

    companion object {
        fun fromDomain(domain: MetricDomain): MetricEntity =
            MetricEntity(
                id = domain.id,
                metricKey = domain.metricKey,
                description = domain.description,
                dslExpression = domain.dslExpression,
                compiledAst = domain.compiledAst,
                isActive = domain.isActive,
                createdAt = domain.createdAt,
                updatedAt = domain.updatedAt,
            )
    }
}
