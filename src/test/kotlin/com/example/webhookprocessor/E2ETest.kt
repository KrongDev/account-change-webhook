package com.example.webhookprocessor

import com.example.webhookprocessor.domain.model.WebhookRequest
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultHandlers
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.nio.charset.StandardCharsets
import java.util.HexFormat

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = ["WEBHOOK_SECRET=test-secret"])
@AutoConfigureMockMvc
class E2ETest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private val secret = "test-secret"

    @Test
    fun `full flow email update and idempotency`() {
        // 0. Setup
        val accountKey = "e2e-account-" + System.currentTimeMillis()
        val eventId = "evt-e2e-" + java.util.UUID.randomUUID().toString()
        
        // 1. Send Webhook
        val request = WebhookRequest(
            eventType = "EMAIL_FORWARDING_CHANGED",
            accountKey = accountKey,
            data = mapOf("newEmail" to "updated@test.com"),
            timestamp = "2023-01-01T12:00:00Z"
        )
        
        val payload = objectMapper.writeValueAsString(request)
        val signature = calculateHmac(payload, secret)

        mockMvc.perform(post("/webhooks/account-changes")
            .header("X-Event-Id", eventId)
            .header("X-Signature", "sha256=$signature")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload))
            .andDo(MockMvcResultHandlers.print())
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.status").value("PROCESSING"))

        // 2. Trigger Processing manually for deterministic test
        mockMvc.perform(post("/inbox/process"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.message").value("Processing started"))
            
        // 3. Verify Account Updated via API
        mockMvc.perform(get("/accounts/$accountKey"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.email").value("updated@test.com"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            
        // 4. Idempotency Check (Send same event again)
        mockMvc.perform(post("/webhooks/account-changes")
            .header("X-Event-Id", eventId)
            .header("X-Signature", "sha256=$signature")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.message").value("Event already processed"))
            .andExpect(jsonPath("$.status").value("DONE"))
    }
    
    private fun calculateHmac(payload: String, secret: String): String {
        val sha256Hmac = Mac.getInstance("HmacSHA256")
        val secretKey = SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256")
        sha256Hmac.init(secretKey)
        val signedBytes = sha256Hmac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        return HexFormat.of().formatHex(signedBytes)
    }
}
