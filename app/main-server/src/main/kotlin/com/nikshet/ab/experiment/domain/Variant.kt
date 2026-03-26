package com.nikshet.ab.experiment.domain

import java.util.*

data class Variant(
    val id: UUID?,
    val name: String,
    val value: String,
    val weight: Int,
)
