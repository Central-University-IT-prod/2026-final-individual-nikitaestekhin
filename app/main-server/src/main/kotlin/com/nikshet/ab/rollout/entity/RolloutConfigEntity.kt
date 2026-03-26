package com.nikshet.ab.rollout.entity

import jakarta.persistence.*
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "rollout_configs")
class RolloutConfigEntity(
    @Id
    @Column(columnDefinition = "uuid")
    val id: UUID = UUID.randomUUID(),

    @Column(name = "experiment_id", nullable = false, unique = true)
    val experimentId: UUID,

    @Column(name = "variant_id", nullable = false)
    val variantId: UUID,

    @Column(name = "start_time", nullable = false)
    val startTime: Instant,

    @Column(name = "end_time", nullable = false)
    val endTime: Instant,

    @Column(name = "default_value", nullable = false)
    val defaultValue: String,

    @Column(name = "enabled", nullable = false)
    var enabled: Boolean = true
)
