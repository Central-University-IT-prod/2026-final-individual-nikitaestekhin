package com.nikshet.ab.common.exception

import org.springframework.http.HttpStatus

class EntityNotFoundException(
    message: String,
) : ServiceException(message, status = HttpStatus.NOT_FOUND)
