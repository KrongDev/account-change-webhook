package com.example.webhookprocessor.controller

import com.example.webhookprocessor.domain.model.WebhookRequest
import com.example.webhookprocessor.domain.model.WebhookResponse
import com.example.webhookprocessor.service.EventProcessingService
import com.example.webhookprocessor.service.IdempotencyResult
import com.example.webhookprocessor.service.IdempotencyService
import com.example.webhookprocessor.service.ProcessingResult
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/webhooks")
class WebhookController(
    private val idempotencyService: IdempotencyService
) {

    @PostMapping("/account-changes")
    fun receiveWebhook(
        @RequestHeader("X-Event-Id") eventId: String,
        @RequestBody request: WebhookRequest
    ): ResponseEntity<WebhookResponse> {
        
        when (val result = idempotencyService.checkAndRegister(eventId, request)) {
            is IdempotencyResult.AlreadyProcessed -> {
                return ResponseEntity.ok(WebhookResponse(true, "Event already processed", eventId, "DONE"))
            }
            is IdempotencyResult.PreviouslyFailed -> {
                 // In an async system, we might want to allow retrying failed events 
                 // by resetting their status to RECEIVED, but for now we follow the existing logic 
                 // where we return the previous failure.
                 return ResponseEntity.ok(WebhookResponse(false, "Event previously failed: ${result.event.errorMessage}", eventId, "FAILED"))
            }
            is IdempotencyResult.InProgress -> {
                 return ResponseEntity.ok(WebhookResponse(true, "Event is currently being processed", eventId, "PROCESSING"))
            }
            is IdempotencyResult.New -> {
                // Event is now registered with status RECEIVED in the database.
            }
        }

        // Processing is handled asynchronously by EventScheduler
        return ResponseEntity.ok(WebhookResponse(true, "Event received and queued for processing", eventId, "PROCESSING"))
    }
}
