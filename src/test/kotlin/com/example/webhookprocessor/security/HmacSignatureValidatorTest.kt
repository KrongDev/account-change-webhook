package com.example.webhookprocessor.security

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.nio.charset.StandardCharsets
import java.util.HexFormat

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HmacSignatureValidatorTest {

    private val secret = "test-secret"
    private val validator = HmacSignatureValidator(secret)

    @Test
    fun `validate returns true for valid signature`() {
        val payload = """{"foo":"bar"}"""
        val signature = calculateHmac(payload, secret)
        assertTrue(validator.validate("sha256=$signature", payload))
    }

    @Test
    fun `validate returns false for invalid signature`() {
        val payload = """{"foo":"bar"}"""
        assertFalse(validator.validate("sha256=invalid", payload))
    }

    @Test
    fun `validate handles missing sha256 prefix`() {
        val payload = """{"foo":"bar"}"""
        val signature = calculateHmac(payload, secret)
        assertTrue(validator.validate(signature, payload))
    }

    @Test
    fun `validate returns false for null signature`() {
        assertFalse(validator.validate(null, "payload"))
    }
    
    @Test
    fun `validate throws exception if secret is not configured`() {
        val emptyValidator = HmacSignatureValidator("")
        assertThrows<IllegalStateException> {
            emptyValidator.validate("sig", "payload")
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
