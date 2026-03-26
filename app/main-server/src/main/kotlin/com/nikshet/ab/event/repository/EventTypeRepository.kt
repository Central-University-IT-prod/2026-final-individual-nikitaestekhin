package com.nikshet.ab.event.repository

import com.nikshet.ab.event.entity.EventTypeEntity
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.Optional
import java.util.UUID

interface EventTypeRepository : JpaRepository<EventTypeEntity, UUID> {
    fun findByEventKey(eventKey: String): Optional<EventTypeEntity>

    fun existsByEventKey(eventKey: String): Boolean

    fun findByEventKeyAndIsActiveTrue(eventKey: String): Optional<EventTypeEntity>

    fun findAllByIsActiveTrue(pageable: Pageable): Page<EventTypeEntity>

    fun findAllByIsActive(
        pageable: Pageable,
        isActive: Boolean,
    ): Page<EventTypeEntity>
}
