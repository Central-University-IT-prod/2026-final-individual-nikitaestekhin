package com.nikshet.ab.common.advice

import com.nikshet.ab.common.dto.response.ErrorResponse
import com.nikshet.ab.common.exception.ServiceException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.HandlerMethodValidationException

@RestControllerAdvice
class GlobalExceptionHandler {
    private val logger = LoggerFactory.getLogger(this.javaClass)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleMethodArgumentNotValidException(ex: MethodArgumentNotValidException): ResponseEntity<ErrorResponse> {
        val errorMessage =
            ex.bindingResult.fieldErrors
                .joinToString(", ") {
                    "${it.field}: ${it.defaultMessage ?: "invalid value"}"
                }.ifEmpty { "Invalid request body" }

        logger.debug("Client sent invalid request: {}", errorMessage)

        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse(message = errorMessage))
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleMismatchedInputException(ex: HttpMessageNotReadableException): ResponseEntity<ErrorResponse> {
        logger.info("Client sent invalid request: {}", ex.message) // TODO: Replace with debug

        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse(message = "Invalid request body structure"))
    }

    @ExceptionHandler(HandlerMethodValidationException::class)
    fun handleValidationException(ex: HandlerMethodValidationException): ResponseEntity<ErrorResponse> {
        var errorMessage = "Invalid request body"
        if (ex.allErrors.isNotEmpty()) {
            errorMessage = ex.allErrors[0].defaultMessage.toString()
        }

        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse(message = errorMessage))
    }

    @ExceptionHandler(AuthorizationDeniedException::class)
    fun handleAuthorizationDeniedException(ex: AuthorizationDeniedException): ResponseEntity<ErrorResponse> {
        val errorMessage = ex.message ?: "Access denied"

        logger.debug("Authorization denied: {}", errorMessage)

        return ResponseEntity
            .status(HttpStatus.FORBIDDEN)
            .body(ErrorResponse(message = errorMessage))
    }

    @ExceptionHandler(ServiceException::class)
    fun handleServiceException(ex: ServiceException): ResponseEntity<ErrorResponse> {
        logger.debug("Service exception occurred: {} (HTTP {})", ex.message, ex.status.value())

        return ResponseEntity
            .status(ex.status)
            .body(ErrorResponse(message = ex.message ?: "Something went wrong"))
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleHttpRequestMethodNotSupportedException(ex: HttpRequestMethodNotSupportedException): ResponseEntity<ErrorResponse> {
        logger.trace("Method not supported: {}", ex.method)

        return ResponseEntity
            .status(HttpStatus.METHOD_NOT_ALLOWED)
            .body(ErrorResponse("Method not allowed"))
    }

    @ExceptionHandler(Exception::class)
    fun handleUndefinedException(ex: Exception): ResponseEntity<ErrorResponse> {
        logger.error("Unexpected internal server error: {} - {}", ex.javaClass.simpleName, ex.message, ex)

        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ErrorResponse(message = "Internal server error"))
    }
}
