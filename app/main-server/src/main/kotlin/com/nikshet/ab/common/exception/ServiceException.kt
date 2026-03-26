package com.nikshet.ab.common.exception

import org.springframework.http.HttpStatus

open class ServiceException(
    message: String,
    val status: HttpStatus,
) : RuntimeException(message)
