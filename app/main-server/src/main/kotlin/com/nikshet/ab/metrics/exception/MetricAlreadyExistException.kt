package com.nikshet.ab.metrics.exception

import com.nikshet.ab.common.exception.ServiceException
import org.springframework.http.HttpStatus

class MetricAlreadyExistException(
    message: String,
) : ServiceException(message, HttpStatus.CONFLICT)
