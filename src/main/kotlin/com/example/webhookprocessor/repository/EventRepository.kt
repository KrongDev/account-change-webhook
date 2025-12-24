package com.example.webhookprocessor.repository

import com.example.webhookprocessor.domain.entity.Event
import com.example.webhookprocessor.domain.model.EventStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface EventRepository : JpaRepository<Event, Long> {
    fun findByEventId(eventId: String): Event?
    fun existsByEventId(eventId: String): Boolean
    fun findAllByStatus(status: EventStatus): List<Event>
    fun findAllByAccountKeyOrderByCreatedAtDesc(accountKey: String): List<Event>
}
