package com.example.webhookprocessor.domain.entity

import com.example.webhookprocessor.domain.model.AccountStatus
import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "accounts", uniqueConstraints = [UniqueConstraint(columnNames = ["account_key"])])
class Account(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "account_key", nullable = false, unique = true)
    val accountKey: String,

    @Column(nullable = false)
    var email: String,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: AccountStatus = AccountStatus.ACTIVE,

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()
) {
    fun updateEmail(newEmail: String) {
        if (!newEmail.contains("@")) {
            throw IllegalArgumentException("Invalid email format")
        }
        this.email = newEmail
        this.updatedAt = LocalDateTime.now()
    }

    fun markAsDeleted() {
        this.status = AccountStatus.DELETED
        this.updatedAt = LocalDateTime.now()
    }

    fun markAsAppleDeleted() {
        this.status = AccountStatus.APPLE_DELETED
        this.updatedAt = LocalDateTime.now()
    }
}
