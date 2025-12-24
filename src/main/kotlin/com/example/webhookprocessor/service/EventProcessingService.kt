package com.example.webhookprocessor.service

import com.example.webhookprocessor.domain.entity.Event
import com.example.webhookprocessor.domain.model.EventStatus
import com.example.webhookprocessor.domain.model.EventType
import com.example.webhookprocessor.domain.model.WebhookRequest
import com.example.webhookprocessor.repository.EventRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

sealed class ProcessingResult {
    object Done : ProcessingResult()
    data class Failed(val message: String) : ProcessingResult()
}

@Service
class EventProcessingService(
    private val eventRepository: EventRepository,
    private val accountService: AccountService,
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Transactional
    fun processEvent(eventId: String): ProcessingResult {
        // Reload event to get latest state
        val event = eventRepository.findByEventId(eventId)
            ?: return ProcessingResult.Failed("Event not found: $eventId")

        if (event.status == EventStatus.DONE) {
             return ProcessingResult.Done
        }

        event.status = EventStatus.PROCESSING
        event.updatedAt = LocalDateTime.now()
        eventRepository.save(event)

        return try {
            when (event.eventType) {
                EventType.EMAIL_FORWARDING_CHANGED.toString() -> processEmailForwardingChanged(event)
                EventType.ACCOUNT_DELETED.toString() -> processAccountDeleted(event)
                else -> processAppleAccountDeleted(event)
            }

            event.status = EventStatus.DONE
            event.processedAt = LocalDateTime.now()
            event.errorMessage = null
            eventRepository.save(event)
            ProcessingResult.Done
        } catch (e: Exception) {
            logger.error("Failed to process event $eventId", e)
            event.status = EventStatus.FAILED
            event.errorMessage = e.message
            event.processedAt = LocalDateTime.now() // Failed at
            eventRepository.save(event)
            ProcessingResult.Failed(e.message ?: "Unknown error")
        }
    }

    private fun processEmailForwardingChanged(event: Event) {
        val request = objectMapper.readValue(event.payload, WebhookRequest::class.java)
        val newEmail = request.data["newEmail"] as? String 
            ?: throw IllegalArgumentException("Missing newEmail in data")
        
        // Ensure account exists or create it, then update
        accountService.getOrCreateAccount(event.accountKey, newEmail)
        accountService.updateEmail(event.accountKey, newEmail)
    }

    private fun processAccountDeleted(event: Event) {
        try {
             accountService.deleteAccount(event.accountKey)
        } catch (e: NoSuchElementException) {
             logger.warn("Account not found for deletion: ${event.accountKey}")
        }
    }

    private fun processAppleAccountDeleted(event: Event) {
        try {
            accountService.markAppleDeleted(event.accountKey, event.eventType)
        } catch (e: NoSuchElementException) {
             logger.warn("Account not found for apple deletion: ${event.accountKey}")
        }
    }
}
