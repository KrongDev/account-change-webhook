package com.example.webhookprocessor.domain.entity

import com.example.webhookprocessor.domain.model.EventStatus
import com.example.webhookprocessor.domain.model.EventType
import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "events", uniqueConstraints = [UniqueConstraint(columnNames = ["event_id"])])
class Event(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "event_id", nullable = false, unique = true)
    val eventId: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false)
    val eventType: EventType,

    @Column(name = "account_key", nullable = false)
    val accountKey: String,

    @Column(nullable = false, columnDefinition = "TEXT")
    val payload: String,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: EventStatus = EventStatus.RECEIVED,

    @Column(name = "error_message", columnDefinition = "TEXT")
    var errorMessage: String? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "processed_at")
    var processedAt: LocalDateTime? = null
)
