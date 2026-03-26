package com.nikshet.ab.user.exception

import com.nikshet.ab.common.exception.ServiceException
import org.springframework.http.HttpStatus

class UserAlreadyExists(
    message: String,
) : ServiceException(message, HttpStatus.CONFLICT)
