package com.example.webhookprocessor.controller

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.time.LocalDateTime

@RestControllerAdvice
class GlobalExceptionHandler {

    private val logger = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleBadRequest(e: IllegalArgumentException): ResponseEntity<Map<String, Any>> {
        return buildResponse(HttpStatus.BAD_REQUEST, "Bad Request", e.message)
    }

    @ExceptionHandler(NoSuchElementException::class)
    fun handleNotFound(e: NoSuchElementException): ResponseEntity<Map<String, Any>> {
        return buildResponse(HttpStatus.NOT_FOUND, "Not Found", e.message)
    }

    @ExceptionHandler(Exception::class)
    fun handleGeneral(e: Exception): ResponseEntity<Map<String, Any>> {
        logger.error("Internal Server Error", e)
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", e.message)
    }

    private fun buildResponse(status: HttpStatus, error: String, message: String?): ResponseEntity<Map<String, Any>> {
        val body = mapOf(
            "error" to error,
            "message" to (message ?: "Unknown error"),
            "timestamp" to LocalDateTime.now().toString()
        )
        return ResponseEntity.status(status).body(body)
    }
}
