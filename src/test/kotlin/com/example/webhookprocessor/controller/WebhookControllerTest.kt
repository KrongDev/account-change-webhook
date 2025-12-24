package com.example.webhookprocessor.controller

import com.example.webhookprocessor.config.WebConfig
import com.example.webhookprocessor.domain.model.WebhookRequest
import com.example.webhookprocessor.security.HmacSignatureValidator
import com.example.webhookprocessor.service.EventProcessingService
import com.example.webhookprocessor.service.IdempotencyResult
import com.example.webhookprocessor.service.IdempotencyService
import com.example.webhookprocessor.service.ProcessingResult
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.eq
import org.mockito.BDDMockito.given
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post

@WebMvcTest(WebhookController::class)
class WebhookControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockBean
    lateinit var hmacSignatureValidator: HmacSignatureValidator

    @MockBean
    private lateinit var idempotencyService: IdempotencyService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @MockBean
    private lateinit var webConfig: WebConfig

    @Test
    fun `receiveWebhook returns 200 PROCESSING when queued successfully`() {
        val eventId = "evt-123"
        val request = WebhookRequest(
            eventType = "EMAIL_FORWARDING_CHANGED",
            accountKey = "acc-1",
            data = mapOf("newEmail" to "test@test.com"),
            timestamp = "2023-01-01"
        )

        given(idempotencyService.checkAndRegister(eventId, request))
            .willReturn(IdempotencyResult.New)

        mockMvc.perform(post("/webhooks/account-changes")
            .header("X-Event-Id", eventId)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk)
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.status").value("PROCESSING"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("Event received and queued for processing"))
    }
}
