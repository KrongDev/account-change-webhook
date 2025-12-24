package com.example.webhookprocessor.domain.model

import com.example.webhookprocessor.annotation.NoArg

@NoArg
data class WebhookRequest(
    val eventType: String,
    val accountKey: String,
    val data: Map<String, Any> = emptyMap(),
    val timestamp: String
)

@NoArg
data class WebhookResponse(
    val success: Boolean,
    val message: String,
    val eventId: String? = null,
    val status: String? = null
)

@NoArg
data class AccountResponse(
    val accountKey: String,
    val email: String,
    val status: String,
    val createdAt: String,
    val updatedAt: String
)

@NoArg
data class EventResponse(
    val eventId: String,
    val eventType: String,
    val accountKey: String,
    val status: String,
    val errorMessage: String?,
    val createdAt: String,
    val processedAt: String?
)
