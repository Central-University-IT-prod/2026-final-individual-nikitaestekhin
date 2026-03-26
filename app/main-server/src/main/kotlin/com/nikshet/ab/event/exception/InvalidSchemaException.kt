package com.nikshet.ab.event.exception

import com.nikshet.ab.common.exception.ServiceException
import org.springframework.http.HttpStatus

class InvalidSchemaException(
    message: String,
) : ServiceException(message, HttpStatus.BAD_REQUEST)
