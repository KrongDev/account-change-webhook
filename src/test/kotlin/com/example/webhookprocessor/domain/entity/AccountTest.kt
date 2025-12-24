package com.example.webhookprocessor.domain.entity

import com.example.webhookprocessor.domain.model.AccountStatus
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class AccountTest {

    @Test
    fun `should create account with default status ACTIVE`() {
        val account = Account(accountKey = "key1", email = "test@example.com")
        
        assertEquals(AccountStatus.ACTIVE, account.status)
        assertEquals("key1", account.accountKey)
        assertNotNull(account.createdAt)
        assertNotNull(account.updatedAt)
    }

    @Test
    fun `should update email validly`() {
        val account = Account(accountKey = "key1", email = "old@example.com")
        val oldUpdatedAt = account.updatedAt
        
        // Wait a bit to ensure timestamp diff (optional, but good for reality check)
        Thread.sleep(10)
        
        account.updateEmail("new@example.com")
        
        assertEquals("new@example.com", account.email)
        assertTrue(account.updatedAt.isAfter(oldUpdatedAt))
    }

    @Test
    fun `should throw exception for invalid email updates`() {
        val account = Account(accountKey = "key1", email = "valid@example.com")
        
        val exception = assertThrows<IllegalArgumentException> {
            account.updateEmail("invalid-email")
        }
        assertEquals("Invalid email format", exception.message)
    }

    @Test
    fun `should mark as DELETED`() {
        val account = Account(accountKey = "key1", email = "test@example.com")
        
        account.markAsDeleted()
        
        assertEquals(AccountStatus.DELETED, account.status)
        assertTrue(account.updatedAt.isAfter(account.createdAt) || account.updatedAt == account.createdAt) // Depending on precision
    }

    @Test
    fun `should mark as APPLE_DELETED`() {
        val account = Account(accountKey = "key1", email = "test@example.com")
        
        account.markAsAppleDeleted()
        
        assertEquals(AccountStatus.APPLE_DELETED, account.status)
    }
}
