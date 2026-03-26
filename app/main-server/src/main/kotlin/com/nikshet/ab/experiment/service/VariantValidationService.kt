package com.nikshet.ab.experiment.service

import com.nikshet.ab.experiment.domain.Variant
import com.nikshet.ab.experiment.exception.BusinessRuleViolationException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
class VariantValidationService {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun validateVariants(variants: List<Variant>) {
        logger.trace("Validating variants: count={}", variants.size)

        val errors = mutableListOf<String>()

        if (variants.isEmpty()) {
            errors += "At least one variant is required"
        }

        val totalWeight = variants.sumOf { it.weight }
        if (totalWeight != 100) {
            errors += "Sum of variant weights ($totalWeight) must equal 100%"
        }

        variants.forEach { v ->
            if (v.weight < 0) {
                errors += "Variant '${v.name}' has negative weight: ${v.weight}"
            }
        }

        val duplicateNames =
            variants
                .groupingBy { it.name }
                .eachCount()
                .filterValues { it > 1 }
                .keys

        if (duplicateNames.isNotEmpty()) {
            errors += "Duplicate variant names: ${duplicateNames.joinToString(", ")}"
        }

        if (errors.isNotEmpty()) {
            logger.info("Variant validation failed: {}", errors.joinToString("; "))
            throw BusinessRuleViolationException(errors.joinToString("; "))
        }

        logger.trace("Variant validation passed")
    }
}
