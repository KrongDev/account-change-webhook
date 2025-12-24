package com.example.webhookprocessor.security

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.HexFormat
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Component
class HmacSignatureValidator(
    @Value("\${WEBHOOK_SECRET:}")
    private val secret: String
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun validate(signature: String?, payload: String): Boolean {
        if (secret.isEmpty()) {
            // In a real production scenario, we might want to fail hard, 
            // but for safety we throw exception to allow configuration fix.
            throw IllegalStateException("WEBHOOK_SECRET is not configured")
        }
        if (signature == null) {
            logger.warn("Missing signature")
            return false
        }

        val cleanSignature = if (signature.startsWith("sha256=")) {
            signature.substring(7)
        } else {
            signature
        }

        return try {
            val hmac = calculateHmac(payload, secret)
            MessageDigest.isEqual(
                cleanSignature.toByteArray(StandardCharsets.UTF_8),
                hmac.toByteArray(StandardCharsets.UTF_8)
            )
        } catch (e: Exception) {
            logger.error("Error validating signature", e)
            false
        }
    }

    private fun calculateHmac(payload: String, secret: String): String {
        val sha256Hmac = Mac.getInstance("HmacSHA256")
        val secretKey = SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256")
        sha256Hmac.init(secretKey)
        val signedBytes = sha256Hmac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        return HexFormat.of().formatHex(signedBytes)
    }
}
