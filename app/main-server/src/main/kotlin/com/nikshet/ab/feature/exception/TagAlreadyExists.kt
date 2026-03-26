package com.nikshet.ab.feature.exception

import com.nikshet.ab.common.exception.ServiceException
import org.springframework.http.HttpStatus

class TagAlreadyExists(
    message: String,
) : ServiceException(message, HttpStatus.CONFLICT)
