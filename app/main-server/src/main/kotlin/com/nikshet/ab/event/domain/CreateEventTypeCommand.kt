package com.nikshet.ab.event.domain

data class CreateEventTypeCommand(
    val eventKey: String,
    val name: String,
    val description: String?,
    val validationSchema: Map<String, Any>,
)
