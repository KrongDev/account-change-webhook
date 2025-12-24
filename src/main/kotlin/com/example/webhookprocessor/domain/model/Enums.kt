package com.example.webhookprocessor.domain.model

enum class EventType(val description: String) {
    EMAIL_FORWARDING_CHANGED("Email forwarding settings changed"),
    ACCOUNT_DELETED("Account deleted");

    companion object {
        fun fromString(value: String): String {
            return when {
                value.endsWith("_ACCOUNT_DELETED") -> value
                value == "EMAIL_FORWARDING_CHANGED" -> EMAIL_FORWARDING_CHANGED.name
                value == "ACCOUNT_DELETED" -> ACCOUNT_DELETED.name
                else -> throw IllegalArgumentException("Unknown event type: ${value}")
            }
        }
    }
}

enum class EventStatus(val description: String) {
    RECEIVED("Event received"),
    PROCESSING("Processing event"),
    DONE("Processing completed"),
    FAILED("Processing failed");

    companion object {
        fun fromString(value: String): EventStatus? = entries.find { it.name == value }
    }
}

enum class AccountStatus(val description: String) {
    ACTIVE("Account is active"),
    DELETED("Account is deleted");

    companion object {
        fun fromString(value: String): String {
            return when {
                value.endsWith("_ACCOUNT_DELETED") -> "${value.substringBefore("_ACCOUNT_DELETED")}_DELETED"
                value == "ACTIVE" -> ACTIVE.name
                value == "DELETED" -> DELETED.name
                else -> throw IllegalArgumentException("Unknown account status: ${value}")
            }
        }
    }
}
