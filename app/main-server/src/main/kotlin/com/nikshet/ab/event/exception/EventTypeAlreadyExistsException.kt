package com.nikshet.ab.event.exception

import com.nikshet.ab.common.exception.ServiceException
import org.springframework.http.HttpStatus

class EventTypeAlreadyExistsException(
    message: String,
) : ServiceException(message, HttpStatus.CONFLICT)
