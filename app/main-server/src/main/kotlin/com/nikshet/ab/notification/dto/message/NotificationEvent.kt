package com.nikshet.ab.notification.dto.message

import com.fasterxml.jackson.annotation.JsonProperty
import com.nikshet.ab.experiment.dto.response.ExperimentVersionResponse
import com.nikshet.ab.notification.domain.NotificationRuleDomain
import java.time.ZonedDateTime
import java.util.*

data class NotificationEvent(
    @JsonProperty("event_id")
    val eventId: UUID,
    @JsonProperty("event_type")
    val eventType: String,
    val timestamp: ZonedDateTime,
    val sourceService: String,
    val severity: NotificationRuleDomain.Severity,
    @JsonProperty("experiment_version")
    val payload: ExperimentVersionResponse,
    val context: EventContext,
)

data class EventContext(
    val reviewGroup: UUID? = null,
    val experimentId: UUID? = null,
    val featureId: String? = null,
    val featureKey: String? = null,
    val experimentName: String? = null,
    @JsonProperty("owner_id")
    val ownerId: String? = null,
    val ownerName: String? = null,
)
