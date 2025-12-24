package com.example.webhookprocessor.service

import com.example.webhookprocessor.domain.model.EventStatus
import com.example.webhookprocessor.repository.EventRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

@Service
class EventScheduler(
    private val eventRepository: EventRepository,
    private val processingService: EventProcessingService
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelay = 5000) // Run every 5 seconds
    fun processReceivedEvents() {
        val receivedEvents = eventRepository.findAllByStatus(EventStatus.RECEIVED)
        if (receivedEvents.isNotEmpty()) {
            logger.info("Found ${receivedEvents.size} events to process")
            receivedEvents.forEach { event ->
                try {
                    processingService.processEvent(event.eventId)
                } catch (e: Exception) {
                    logger.error("Error triggering processing for event ${event.eventId}", e)
                }
            }
        }
    }
}
