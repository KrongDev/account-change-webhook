package com.example.webhookprocessor.controller

import com.example.webhookprocessor.domain.entity.Event
import com.example.webhookprocessor.domain.model.EventStatus
import com.example.webhookprocessor.domain.model.EventType
import com.example.webhookprocessor.repository.EventRepository
import com.example.webhookprocessor.service.EventProcessingService
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest
@AutoConfigureMockMvc
class InboxControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockBean
    private lateinit var eventRepository: EventRepository

    @MockBean
    private lateinit var processingService: EventProcessingService

    @Test
    fun `getEvent returns 200 and details when found`() {
        val event = Event(eventId = "evt1", eventType = EventType.EMAIL_FORWARDING_CHANGED.name, accountKey = "k1", payload = "{}", status = EventStatus.DONE)
        given(eventRepository.findByEventId("evt1")).willReturn(event)

        mockMvc.perform(get("/inbox/events/evt1")
            .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.eventId").value("evt1"))
            .andExpect(jsonPath("$.status").value("DONE"))
    }

    @Test
    fun `getEvent returns 404 when not found`() {
        given(eventRepository.findByEventId("unknown")).willReturn(null)

        mockMvc.perform(get("/inbox/events/unknown")
            .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNotFound)
    }

    @Test
    fun `triggerProcessing should process received events`() {
        val event = Event(eventId = "evt1", eventType = EventType.EMAIL_FORWARDING_CHANGED.name, accountKey = "k1", payload = "{}", status = EventStatus.RECEIVED)
        given(eventRepository.findAllByStatus(EventStatus.RECEIVED)).willReturn(listOf(event))
        given(processingService.processEvent("evt1")).willReturn(com.example.webhookprocessor.service.ProcessingResult.Done)

        mockMvc.perform(post("/inbox/process")
            .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.eventCount").value(1))
            .andExpect(jsonPath("$.message").value("Processing started"))
        
        then(processingService).should().processEvent("evt1")
    }
}
