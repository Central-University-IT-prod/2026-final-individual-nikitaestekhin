package com.nikshet.ab.security.exception

import com.nikshet.ab.common.exception.ServiceException
import org.springframework.http.HttpStatus

class UnauthorizedException(
    message: String = "Not authorized",
) : ServiceException(message, HttpStatus.UNAUTHORIZED)
