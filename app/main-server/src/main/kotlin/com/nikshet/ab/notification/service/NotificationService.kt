package com.nikshet.ab.notification.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.notification.domain.*
import com.nikshet.ab.notification.entity.NotificationChannelEntity
import com.nikshet.ab.notification.entity.NotificationRuleChannelEntity
import com.nikshet.ab.notification.entity.NotificationRuleChannelKey
import com.nikshet.ab.notification.entity.NotificationRuleEntity
import com.nikshet.ab.notification.repository.NotificationChannelRepository
import com.nikshet.ab.notification.repository.NotificationRuleChannelRepository
import com.nikshet.ab.notification.repository.NotificationRuleRepository
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.*

@Service
class NotificationService(
    private val channelRepository: NotificationChannelRepository,
    private val ruleRepository: NotificationRuleRepository,
    private val ruleChannelRepository: NotificationRuleChannelRepository,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun getAllChannels(
        type: NotificationChannelDomain.ChannelType?,
        isActive: Boolean?,
        pageable: Pageable,
    ): Page<NotificationChannelDomain> {
        logger.trace("Fetching notification channels with filters: type={}, isActive={}", type, isActive)
        val page = channelRepository.findAllWithFilters(type, isActive, pageable)
        logger.trace("Found {} channels matching criteria", page.totalElements)
        return page.map { NotificationChannelDomain.fromEntity(it) }
    }

    @Transactional(readOnly = true)
    fun getChannelById(id: UUID): NotificationChannelDomain {
        logger.trace("Fetching notification channel by ID: {}", id)
        val entity =
            channelRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Notification channel with id '$id' not found") }
        logger.trace("Channel found: {} (type: {})", id, entity.type)
        return NotificationChannelDomain.fromEntity(entity)
    }

    @Transactional
    fun createChannel(command: CreateNotificationChannelCommand): NotificationChannelDomain {
        logger.info("Creating notification channel: type={}, address={}", command.type, command.address)

//        if (channelRepository.existsByAddressAndType(command.address, command.type)) {
//            logger.warn("Channel with address '{}' and type '{}' already exists", command.address, command.type)
//            throw ServiceException(
//                "Channel with this address and type already exists",
//                HttpStatus.CONFLICT
//            )
//        }

        val entity =
            NotificationChannelEntity(
                type = command.type,
                address = command.address,
                name = command.name,
                isActive = command.isActive,
            )

        val saved = channelRepository.save(entity)
        logger.info("Notification channel created successfully: id={}, type={}", saved.id, saved.type)
        return NotificationChannelDomain.fromEntity(saved)
    }

    @Transactional
    fun updateChannel(command: UpdateNotificationChannelCommand): NotificationChannelDomain {
        logger.info("Updating notification channel: id={}", command.id)

        val entity =
            channelRepository
                .findById(command.id)
                .orElseThrow { EntityNotFoundException("Notification channel with id '${command.id}' not found") }

        logger.trace("Current channel state: type={}, isActive={}", entity.type, entity.isActive)

        command.address?.let {
            logger.trace("Updating address for channel '{}'", entity.id)
            entity.address = it
        }

        command.name?.let {
            logger.trace("Updating name for channel '{}'", entity.id)
            entity.name = it
        }

        command.isActive?.let {
            logger.trace("Updating active status for channel '{}' to {}", entity.id, it)
            entity.isActive = it
        }

        val updated = channelRepository.save(entity)
        logger.info("Notification channel updated successfully: id={}", updated.id)
        return NotificationChannelDomain.fromEntity(updated)
    }

    @Transactional
    fun deleteChannel(id: UUID) {
        logger.info("Deleting notification channel: id={}", id)

        val entity =
            channelRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Notification channel with id '$id' not found") }

        channelRepository.delete(entity)
        logger.info("Notification channel deleted successfully: id={}", id)
    }

    @Transactional(readOnly = true)
    fun getAllRules(
        eventType: String?,
        severity: NotificationRuleEntity.Severity?,
        featureId: UUID?,
        isActive: Boolean?,
        pageable: Pageable,
    ): Page<NotificationRuleDomain> {
        logger.trace(
            "Fetching notification rules with filters: eventType={}, severity={}, featureId={}, isActive={}",
            eventType,
            severity,
            featureId,
            isActive,
        )
        val page = ruleRepository.findAllWithFilters(eventType, severity, featureId, isActive, pageable)
        logger.trace("Found {} rules matching criteria", page.totalElements)
        return page.map { entity ->
            val channelIds = ruleChannelRepository.findAllByRuleId(entity.id!!).map { it.channel.id!! }
            NotificationRuleDomain.fromEntity(entity, channelIds)
        }
    }

    @Transactional(readOnly = true)
    fun getRuleById(id: UUID): NotificationRuleDomain {
        logger.trace("Fetching notification rule by ID: {}", id)
        val entity =
            ruleRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Notification rule with id '$id' not found") }
        val channelIds = ruleChannelRepository.findAllByRuleId(id).map { it.channel.id!! }
        logger.trace("Rule found: {} (name: {})", id, entity.name)
        return NotificationRuleDomain.fromEntity(entity, channelIds)
    }

    @Transactional
    fun createRule(command: CreateNotificationRuleCommand): NotificationRuleDomain {
        logger.info("Creating notification rule: name={}, eventType={}", command.name, command.eventType)

        val entity =
            NotificationRuleEntity(
                name = command.name,
                eventType = command.eventType,
                severity = command.severity?.let { NotificationRuleEntity.Severity.valueOf(it.name) },
                featureId = command.featureId,
                reviewGroupId = command.reviewGroupId,
                messageTemplate = command.messageTemplate,
                rateLimit = command.rateLimit,
                rateLimitWindowSec = command.rateLimitWindowSec ?: 3600,
                isActive = command.isActive,
            )

        val saved = ruleRepository.save(entity)
        logger.trace("Rule saved with ID: {}", saved.id)

        if (command.channelIds.isNotEmpty()) {
            val ruleChannels =
                command.channelIds.map { channelId ->
                    val channel =
                        channelRepository
                            .findById(channelId)
                            .orElseThrow { EntityNotFoundException("Channel with id '$channelId' not found") }

                    NotificationRuleChannelEntity(
                        id =
                            NotificationRuleChannelKey(
                                ruleId = saved.id!!,
                                channelId = channelId,
                            ),
                        rule = saved,
                        channel = channel,
                    )
                }
            ruleChannelRepository.saveAll(ruleChannels)
            logger.trace("Linked {} channels to rule {}", ruleChannels.size, saved.id)
        }

        logger.info("Notification rule created successfully: id={}", saved.id)
        return getRuleById(saved.id!!)
    }

    @Transactional
    fun updateRule(command: UpdateNotificationRuleCommand): NotificationRuleDomain {
        logger.info("Updating notification rule: id={}", command.id)

        val entity =
            ruleRepository
                .findById(command.id)
                .orElseThrow { EntityNotFoundException("Notification rule with id '${command.id}' not found") }

        logger.trace("Current rule state: name={}, isActive={}", entity.name, entity.isActive)

        command.name?.let {
            logger.trace("Updating name for rule '{}'", entity.id)
            entity.name = it
        }

        command.eventType?.let {
            logger.trace("Updating event type for rule '{}' to {}", entity.id, it)
            entity.eventType = it
        }

        command.severity?.let {
            logger.trace("Updating severity for rule '{}' to {}", entity.id, it)
            entity.severity = NotificationRuleEntity.Severity.valueOf(it.name)
        }

        command.featureId?.let {
            logger.trace("Updating feature ID for rule '{}' to {}", entity.id, it)
            entity.featureId = it
        }

        command.reviewGroupId?.let {
            logger.trace("Updating review group ID for rule '{}' to {}", entity.id, it)
            entity.reviewGroupId = it
        }

        command.messageTemplate?.let {
            logger.trace("Updating message template for rule '{}'", entity.id)
            entity.messageTemplate = it
        }

        command.rateLimit?.let {
            logger.trace("Updating rate limit for rule '{}' to {}", entity.id, it)
            entity.rateLimit = it
        }

        command.rateLimitWindowSec?.let {
            logger.trace("Updating rate limit window for rule '{}' to {}", entity.id, it)
            entity.rateLimitWindowSec = it
        }

        command.isActive?.let {
            logger.trace("Updating active status for rule '{}' to {}", entity.id, it)
            entity.isActive = it
        }

        val updated = ruleRepository.save(entity)

        command.channelIds?.let { newChannelIds ->
            logger.trace("Updating channel links for rule '{}'", updated.id)
            ruleChannelRepository.deleteAllByRuleId(updated.id!!)

            if (newChannelIds.isNotEmpty()) {
                val ruleChannels =
                    newChannelIds.map { channelId ->
                        val channel =
                            channelRepository
                                .findById(channelId)
                                .orElseThrow { EntityNotFoundException("Channel with id '$channelId' not found") }

                        NotificationRuleChannelEntity(
                            id =
                                NotificationRuleChannelKey(
                                    ruleId = updated.id!!,
                                    channelId = channelId,
                                ),
                            rule = updated,
                            channel = channel,
                        )
                    }
                ruleChannelRepository.saveAll(ruleChannels)
                logger.trace("Linked {} channels to rule {}", ruleChannels.size, updated.id)
            }
        }

        logger.info("Notification rule updated successfully: id={}", updated.id)
        return getRuleById(updated.id!!)
    }

    @Transactional
    fun deleteRule(id: UUID) {
        logger.info("Deleting notification rule: id={}", id)

        val entity =
            ruleRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Notification rule with id '$id' not found") }

        ruleRepository.delete(entity)
        logger.info("Notification rule deleted successfully: id={}", id)
    }
}
