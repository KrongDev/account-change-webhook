package com.example.webhookprocessor.service

import com.example.webhookprocessor.domain.entity.Event
import com.example.webhookprocessor.domain.model.EventStatus
import com.example.webhookprocessor.domain.model.EventType
import com.example.webhookprocessor.repository.EventRepository
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.mockk.*
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class EventProcessingServiceTest {

    private val eventRepository = mockk<EventRepository>()
    private val accountService = mockk<AccountService>()
    private val objectMapper = spyk(jacksonObjectMapper()) // Use real object mapper or spy

    private val service = EventProcessingService(eventRepository, accountService, objectMapper)

    @Test
    fun `processEvent with EMAIL_FORWARDING_CHANGED updates email`() {
        val eventId = "evt-1"
        val payload = """{"eventType":"EMAIL_FORWARDING_CHANGED", "accountKey":"acc-1", "timestamp":"2023", "data":{"newEmail":"new@example.com"}}"""
        
        val event = Event(
            eventId = eventId,
            eventType = EventType.EMAIL_FORWARDING_CHANGED,
            accountKey = "acc-1",
            payload = payload,
            status = EventStatus.RECEIVED
        )

        every { eventRepository.findByEventId(eventId) } returns event
        every { eventRepository.save(any()) } returns event
        every { accountService.getOrCreateAccount("acc-1", "new@example.com") } returns mockk(relaxed = true)
        justRun { accountService.updateEmail("acc-1", "new@example.com") }

        val result = service.processEvent(eventId)

        assertEquals(ProcessingResult.Done, result)
        assertEquals(EventStatus.DONE, event.status)
        
        verify { 
            accountService.getOrCreateAccount("acc-1", "new@example.com")
            accountService.updateEmail("acc-1", "new@example.com")
            eventRepository.save(event) 
        }
    }

    @Test
    fun `processEvent with ACCOUNT_DELETED deletes account`() {
        val eventId = "evt-2"
        val payload = """{"eventType":"ACCOUNT_DELETED", "accountKey":"acc-2", "timestamp":"2023"}"""

        val event = Event(
            eventId = eventId,
            eventType = EventType.ACCOUNT_DELETED,
            accountKey = "acc-2",
            payload = payload,
            status = EventStatus.RECEIVED
        )

        every { eventRepository.findByEventId(eventId) } returns event
        every { eventRepository.save(any()) } returns event
        justRun { accountService.deleteAccount("acc-2") }

        val result = service.processEvent(eventId)

        assertEquals(ProcessingResult.Done, result)
        assertEquals(EventStatus.DONE, event.status)
        verify { accountService.deleteAccount("acc-2") }
    }
}
