package com.nikshet.ab.experiment.exception

import com.nikshet.ab.common.exception.ServiceException
import org.springframework.http.HttpStatus

class BusinessRuleViolationException(
    message: String,
) : ServiceException(message, HttpStatus.BAD_REQUEST)
