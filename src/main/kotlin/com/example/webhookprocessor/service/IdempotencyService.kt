package com.example.webhookprocessor.service

import com.example.webhookprocessor.domain.entity.Event
import com.example.webhookprocessor.domain.model.EventStatus
import com.example.webhookprocessor.domain.model.EventType
import com.example.webhookprocessor.domain.model.WebhookRequest
import com.example.webhookprocessor.repository.EventRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

sealed class IdempotencyResult {
    object New : IdempotencyResult()
    data class AlreadyProcessed(val event: Event) : IdempotencyResult()
    data class InProgress(val event: Event) : IdempotencyResult()
    data class PreviouslyFailed(val event: Event) : IdempotencyResult()
}

@Service
class IdempotencyService(
    private val eventRepository: EventRepository,
    private val objectMapper: ObjectMapper
) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun checkAndRegister(eventId: String, request: WebhookRequest): IdempotencyResult {
        val existingEvent = eventRepository.findByEventId(eventId)
        
        if (existingEvent != null) {
            return when (existingEvent.status) {
                EventStatus.DONE -> IdempotencyResult.AlreadyProcessed(existingEvent)
                EventStatus.PROCESSING, EventStatus.RECEIVED -> IdempotencyResult.InProgress(existingEvent)
                EventStatus.FAILED -> IdempotencyResult.PreviouslyFailed(existingEvent)
            }
        }

        // Create new event
        val eventType = EventType.fromString(request.eventType) 
            ?: throw IllegalArgumentException("Unknown event type: ${request.eventType}")

        val payloadJson = objectMapper.writeValueAsString(request)

        val newEvent = Event(
            eventId = eventId,
            eventType = eventType,
            accountKey = request.accountKey,
            payload = payloadJson,
            status = EventStatus.RECEIVED
        )
        
        eventRepository.save(newEvent)
        return IdempotencyResult.New
    }
}
