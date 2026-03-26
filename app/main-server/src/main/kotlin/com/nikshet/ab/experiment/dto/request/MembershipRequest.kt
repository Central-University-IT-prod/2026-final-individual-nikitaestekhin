package com.nikshet.ab.experiment.dto.request

import jakarta.validation.constraints.NotNull
import java.util.*

data class MembershipRequest(
    @field:NotNull(message = "User ID is required")
    var userId: UUID,
)
