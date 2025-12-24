package com.example.webhookprocessor.domain.model

enum class EventType(val description: String) {
    EMAIL_FORWARDING_CHANGED("Email forwarding settings changed"),
    ACCOUNT_DELETED("Account deleted"),
    APPLE_ACCOUNT_DELETED("Apple account deleted");

    companion object {
        fun fromString(value: String): EventType? = entries.find { it.name == value }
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
    DELETED("Account is deleted"),
    APPLE_DELETED("Apple account is deleted");

    companion object {
        fun fromString(value: String): AccountStatus? = entries.find { it.name == value }
    }
}
