package com.nikshet.ab.security.exception

import com.nikshet.ab.common.exception.ServiceException
import org.springframework.http.HttpStatus

class AccessDeniedException(
    message: String = "Access denied",
) : ServiceException(message, HttpStatus.FORBIDDEN)
