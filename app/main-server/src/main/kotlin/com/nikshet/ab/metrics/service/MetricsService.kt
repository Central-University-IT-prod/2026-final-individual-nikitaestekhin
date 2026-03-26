package com.nikshet.ab.metrics.service

import com.nikshet.ab.common.exception.EntityNotFoundException
import com.nikshet.ab.common.exception.ServiceException
import com.nikshet.ab.metrics.domain.CreateMetricCommand
import com.nikshet.ab.metrics.domain.MetricDomain
import com.nikshet.ab.metrics.domain.UpdateMetricCommand
import com.nikshet.ab.metrics.entity.MetricEntity
import com.nikshet.ab.metrics.exception.MetricAlreadyExistException
import com.nikshet.ab.metrics.repository.MetricRepository
import com.nikshet.ab.proto.DslServiceGrpc
import com.nikshet.ab.proto.MetricServiceProto
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.*

@Service
class MetricsService(
    private val metricRepository: MetricRepository,
    private val dslService: DslServiceGrpc.DslServiceBlockingStub,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun getAllMetrics(
        metricKey: String?,
        isActive: Boolean?,
        pageable: Pageable,
    ): Page<MetricDomain> {
        logger.trace("Fetching metrics with filters: metricKey={}, isActive={}", metricKey, isActive)
        val page =
            metricRepository
                .findAllWithFilters(metricKey, isActive, pageable)
                .map { it.toDomain() }
        logger.trace("Found {} metrics matching criteria", page.totalElements)
        return page
    }

    @Transactional(readOnly = true)
    fun getMetricById(id: UUID): MetricDomain {
        logger.trace("Fetching metric by ID: {}", id)
        val entity =
            metricRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Metric with id '$id' not found") }
        logger.trace("Metric found: {} (key: {})", id, entity.metricKey)
        return entity.toDomain()
    }

    @Transactional(readOnly = true)
    fun getMetricByKey(metricKey: String): MetricDomain {
        logger.trace("Fetching metric by key: {}", metricKey)
        val entity =
            metricRepository.findByMetricKey(metricKey)
                ?: throw EntityNotFoundException("Metric with key '$metricKey' not found")
        logger.trace("Metric found: {} (id: {})", metricKey, entity.id)
        return entity.toDomain()
    }

    @Transactional
    fun createMetric(command: CreateMetricCommand): MetricDomain {
        logger.info("Creating metric: key={}", command.metricKey)

        if (metricRepository.existsByMetricKey(command.metricKey)) {
            logger.info("Metric key '{}' already exists", command.metricKey)
            throw MetricAlreadyExistException("Metric with key '${command.metricKey}' already exists")
        }

        val compiledAst = compileMetricDsl(command.dslExpression, command.metricKey)

        val entity =
            MetricEntity(
                metricKey = command.metricKey,
                description = command.description,
                dslExpression = command.dslExpression,
                compiledAst = compiledAst,
                isActive = true,
            )

        val saved = metricRepository.save(entity)
        logger.info("Metric created successfully: id={}, key={}", saved.id, saved.metricKey)
        return saved.toDomain()
    }

    @Transactional
    fun updateMetric(command: UpdateMetricCommand): MetricDomain {
        logger.info("Updating metric: id={}", command.id)

        val entity =
            metricRepository
                .findById(command.id)
                .orElseThrow { EntityNotFoundException("Metric with id '${command.id}' not found") }

        logger.trace("Current metric state: key={}, isActive={}", entity.metricKey, entity.isActive)

        command.description?.let {
            logger.trace("Updating description for metric '{}'", entity.metricKey)
            entity.description = it
        }

        command.isActive?.let {
            logger.trace("Updating active status for metric '{}' to {}", entity.metricKey, it)
            entity.isActive = it
        }

        val updated = metricRepository.save(entity)
        logger.info("Metric updated successfully: id={}, key={}", updated.id, updated.metricKey)
        return updated.toDomain()
    }

    @Transactional
    fun deleteMetric(id: UUID) {
        logger.info("Soft-deleting metric: id={}", id)

        val entity =
            metricRepository
                .findById(id)
                .orElseThrow { EntityNotFoundException("Metric with id '$id' not found") }

        entity.isActive = false
        metricRepository.save(entity)
        logger.info("Metric soft-deleted successfully: id={}, key={}", id, entity.metricKey)
    }

    private fun compileMetricDsl(
        dslText: String,
        metricKey: String,
    ): String {
        logger.debug("Compiling DSL for metric '{}'", metricKey)
        val response =
            dslService.compileMetric(
                MetricServiceProto.CompileRequest
                    .newBuilder()
                    .setDslExpression(dslText)
                    .build(),
            )

        if (response.status != MetricServiceProto.MetricOperationStatus.SUCCESS) {
            val errorMsg = "DSL compilation failed: ${response.errorsList ?: "Unknown error"}"
            logger.warn("Invalid DSL for metric '{}': {}", metricKey, errorMsg)
            throw ServiceException(
                "Invalid metric DSL: ${response.errorsList}",
                HttpStatus.BAD_REQUEST,
            )
        }

        if (response.compiledBase64.isNullOrBlank()) {
            logger.error("gRPC returned success but missing compiled AST for metric '{}'", metricKey)
            throw ServiceException(
                "Internal error: Compiled AST is missing",
                HttpStatus.INTERNAL_SERVER_ERROR,
            )
        }

        logger.debug("DSL compiled successfully for metric '{}'", metricKey)
        return response.compiledBase64
    }
}
