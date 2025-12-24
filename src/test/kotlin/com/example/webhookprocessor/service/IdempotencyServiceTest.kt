package com.example.webhookprocessor.service

import com.example.webhookprocessor.domain.entity.Event
import com.example.webhookprocessor.domain.model.EventStatus
import com.example.webhookprocessor.domain.model.EventType
import com.example.webhookprocessor.domain.model.WebhookRequest
import com.example.webhookprocessor.repository.EventRepository
import com.fasterxml.jackson.databind.ObjectMapper
import io.mockk.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class IdempotencyServiceTest {

    private val eventRepository = mockk<EventRepository>()
    private val objectMapper = spyk(ObjectMapper())
    private val idempotencyService = IdempotencyService(eventRepository, objectMapper)

    private val request = WebhookRequest(
        eventType = "EMAIL_FORWARDING_CHANGED",
        accountKey = "key1",
        data = mapOf("newEmail" to "test@test.com"),
        timestamp = "2023-01-01"
    )
    private val eventId = "evt-1"

    @Test
    fun `checkAndRegister returns New when event does not exist`() {
        every { eventRepository.findByEventId(eventId) } returns null
        every { eventRepository.save(any()) } returnsArgument 0

        val result = idempotencyService.checkAndRegister(eventId, request)

        assertTrue(result is IdempotencyResult.New)
        verify { eventRepository.save(match { it.eventId == eventId && it.status == EventStatus.RECEIVED }) }
    }

    @Test
    fun `checkAndRegister returns AlreadyProcessed when status is DONE`() {
        val existingEvent = Event(eventId = eventId, eventType = EventType.EMAIL_FORWARDING_CHANGED.name, accountKey = "key1", payload = "{}", status = EventStatus.DONE)
        every { eventRepository.findByEventId(eventId) } returns existingEvent

        val result = idempotencyService.checkAndRegister(eventId, request)

        assertTrue(result is IdempotencyResult.AlreadyProcessed)
        verify(exactly = 0) { eventRepository.save(any()) }
    }

    @Test
    fun `checkAndRegister returns InProgress when status is PROCESSING`() {
        val existingEvent = Event(eventId = eventId, eventType = EventType.EMAIL_FORWARDING_CHANGED.name, accountKey = "key1", payload = "{}", status = EventStatus.PROCESSING)
        every { eventRepository.findByEventId(eventId) } returns existingEvent

        val result = idempotencyService.checkAndRegister(eventId, request)

        assertTrue(result is IdempotencyResult.InProgress)
    }

    @Test
    fun `checkAndRegister returns PreviouslyFailed when status is FAILED`() {
        val existingEvent = Event(eventId = eventId, eventType = EventType.EMAIL_FORWARDING_CHANGED.name, accountKey = "key1", payload = "{}", status = EventStatus.FAILED, errorMessage = "Error")
        every { eventRepository.findByEventId(eventId) } returns existingEvent

        val result = idempotencyService.checkAndRegister(eventId, request)

        assertTrue(result is IdempotencyResult.PreviouslyFailed)
        assertEquals("Error", (result as IdempotencyResult.PreviouslyFailed).event.errorMessage)
    }
}
