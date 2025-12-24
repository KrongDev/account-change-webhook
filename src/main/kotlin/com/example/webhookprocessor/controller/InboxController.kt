package com.example.webhookprocessor.controller

import com.example.webhookprocessor.domain.model.EventResponse
import com.example.webhookprocessor.domain.model.EventStatus
import com.example.webhookprocessor.repository.EventRepository
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.format.DateTimeFormatter

@RestController
@RequestMapping("/inbox")
class InboxController(
    private val eventRepository: EventRepository,
    private val processingService: com.example.webhookprocessor.service.EventProcessingService
) {
    @GetMapping("/events/{eventId}")
    fun getEvent(@PathVariable eventId: String): ResponseEntity<EventResponse> {
        val event = eventRepository.findByEventId(eventId)
            ?: throw NoSuchElementException("Event not found")
            
        return ResponseEntity.ok(
            EventResponse(
                eventId = event.eventId,
                eventType = event.eventType.name,
                accountKey = event.accountKey,
                status = event.status.name,
                errorMessage = event.errorMessage,
                createdAt = event.createdAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                processedAt = event.processedAt?.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            )
        )
    }

    @PostMapping("/process")
    fun triggerProcessing(): ResponseEntity<Map<String, Any>> {
        val receivedEvents = eventRepository.findAllByStatus(EventStatus.RECEIVED)
        val count = receivedEvents.size
        
        if (count == 0) {
            return ResponseEntity.ok(mapOf(
                "message" to "No events to process",
                "eventCount" to 0,
                "startedAt" to java.time.LocalDateTime.now().toString()
            ))
        }

        // Processing logic: Iterate and process synchronously for simplicity, or just return that we started.
        // Spec says "Processing started". Since we are synchronous in this simple impl, we can process them loop.
        // In a real async system, we would trigger a job. Here we will just process them to be helpful.
        
        receivedEvents.forEach { event ->
            processingService.processEvent(event.eventId)
        }

        return ResponseEntity.ok(mapOf(
            "message" to "Processing started",
            "eventCount" to count,
            "startedAt" to java.time.LocalDateTime.now().toString()
        ))
    }
}
