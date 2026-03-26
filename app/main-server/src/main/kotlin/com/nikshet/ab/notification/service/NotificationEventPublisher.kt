package com.nikshet.ab.notification.service

import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.experiment.dto.response.ExperimentVersionResponse
import com.nikshet.ab.notification.domain.NotificationRuleDomain
import com.nikshet.ab.notification.dto.message.EventContext
import com.nikshet.ab.notification.dto.message.NotificationEvent
import org.slf4j.LoggerFactory
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import java.time.ZonedDateTime
import java.util.*

@Service
class NotificationEventPublisher(
    private val rabbitTemplate: RabbitTemplate,
    @Value($$"${notification.rabbitmq.exchange.name:ab.notifications}")
    private val exchangeName: String,
    @Value($$"${spring.application.name:admin-server}")
    private val serviceName: String,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun publishExperimentEvent(
        eventType: ExperimentEventType,
        experimentVersion: ExperimentVersionResponse,
        context: EventContext = EventContext(),
    ) {
        val event =
            NotificationEvent(
                eventId = UUID.randomUUID(),
                eventType = eventType.value,
                timestamp = ZonedDateTime.now(),
                sourceService = serviceName,
                severity = getSeverityForEventType(eventType),
                payload = experimentVersion,
                context = context,
            )

        publishEvent(event, eventType.routingKey)
    }

    fun publishGuardrailEvent(
        experimentVersion: ExperimentVersionResponse,
        context: EventContext = EventContext(),
    ) {
        val event =
            NotificationEvent(
                eventId = UUID.randomUUID(),
                eventType = "guardrail.triggered",
                timestamp = ZonedDateTime.now(),
                sourceService = serviceName,
                severity = NotificationRuleDomain.Severity.CRITICAL,
                payload = experimentVersion,
                context = context,
            )

        publishEvent(event, "guardrail.triggered")
    }

    private fun publishEvent(
        event: NotificationEvent,
        routingKey: String,
    ) {
        try {
            logger.info("Publishing notification event: type={}, routingKey={}", event.eventType, routingKey)

            rabbitTemplate.convertAndSend(
                exchangeName,
                routingKey,
                event,
            )

            logger.debug("Event published successfully: eventId={}", event.eventId)
        } catch (e: Exception) {
            logger.error("Failed to publish notification event: type={}, error={}", event.eventType, e.message, e)
            throw NotificationPublishException("Failed to publish notification event: ${e.message}")
        }
    }

    private fun getSeverityForEventType(eventType: ExperimentEventType): NotificationRuleDomain.Severity =
        when (eventType) {
            ExperimentEventType.GUARDRAIL_TRIGGERED -> NotificationRuleDomain.Severity.CRITICAL
            ExperimentEventType.EXPERIMENT_DECLINED,
            ExperimentEventType.EXPERIMENT_PAUSED,
            ExperimentEventType.EXPERIMENT_APPROVED,
            -> NotificationRuleDomain.Severity.WARNING

            else -> NotificationRuleDomain.Severity.INFO
        }
}

enum class ExperimentEventType(
    val value: String,
    val routingKey: String,
) {
    EXPERIMENT_CREATED("experiment.created", "experiment.created"),
    EXPERIMENT_SENT_FOR_REVIEW("experiment.sent_for_review", "experiment.sent_for_review"),
    EXPERIMENT_APPROVED("experiment.approved", "experiment.approved"),
    EXPERIMENT_DECLINED("experiment.declined", "experiment.declined"),
    EXPERIMENT_STARTED("experiment.started", "experiment.started"),
    EXPERIMENT_PAUSED("experiment.paused", "experiment.paused"),
    EXPERIMENT_RESUMED("experiment.resumed", "experiment.resumed"),
    EXPERIMENT_COMPLETED("experiment.completed", "experiment.completed"),
    EXPERIMENT_ARCHIVED("experiment.archived", "experiment.archived"),
    GUARDRAIL_TRIGGERED("experiment.guardrail_triggered", "guardrail.triggered"),
}

class NotificationPublishException(
    message: String,
) : ServiceException(message, HttpStatus.INTERNAL_SERVER_ERROR)
