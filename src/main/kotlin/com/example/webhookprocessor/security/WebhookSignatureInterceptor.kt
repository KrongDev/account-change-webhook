package com.example.webhookprocessor.security

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor
import java.nio.charset.StandardCharsets

@Component
class WebhookSignatureInterceptor(
    private val validator: HmacSignatureValidator
) : HandlerInterceptor {

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        // Double check path if needed, though WebConfig handles it.
        // Also checks headers presence
        val signature = request.getHeader("X-Signature")
        val eventId = request.getHeader("X-Event-Id")

        if (signature.isNullOrBlank() || eventId.isNullOrBlank()) {
             // We can return 400 or 401. Prompt says 401 for signature failure, but missing headers?
             // Prompt 3-2: "X-Event-Id (필수, 검증만 존재 여부 확인)"
             // "검증 실패 시 401 Unauthorized"
            response.status = HttpServletResponse.SC_UNAUTHORIZED
            response.contentType = "application/json"
            response.writer.write("{\"error\": \"Missing required headers\"}")
            return false
        }

        // Read body
        val payload = try {
            String(request.inputStream.readAllBytes(), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
        
        if (!validator.validate(signature, payload)) {
             response.status = HttpServletResponse.SC_UNAUTHORIZED
             response.contentType = "application/json"
             response.writer.write("{\"error\": \"Invalid signature\"}")
             return false
        }
        
        request.setAttribute("eventId", eventId)
        return true
    }
}
