package com.example.webhookprocessor.service

import com.example.webhookprocessor.domain.entity.Account
import com.example.webhookprocessor.domain.model.AccountStatus
import com.example.webhookprocessor.repository.AccountRepository
import io.mockk.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class AccountServiceTest {

    private val accountRepository = mockk<AccountRepository>()
    private val accountService = AccountService(accountRepository)

    @Test
    fun `getOrCreateAccount should return existing account`() {
        val existingAccount = Account(accountKey = "key1", email = "existing@test.com")
        every { accountRepository.findByAccountKey("key1") } returns existingAccount

        val result = accountService.getOrCreateAccount("key1", "new@test.com") // Email ignored if exists

        assertEquals(existingAccount, result)
        verify(exactly = 0) { accountRepository.save(any()) }
    }

    @Test
    fun `getOrCreateAccount should create new account if missing`() {
        every { accountRepository.findByAccountKey("key1") } returns null
        val newAccountSlot = slot<Account>()
        every { accountRepository.save(capture(newAccountSlot)) } returnsArgument 0

        val result = accountService.getOrCreateAccount("key1", "new@test.com")

        assertEquals("key1", result.accountKey)
        assertEquals("new@test.com", result.email)
        assertEquals(AccountStatus.ACTIVE.name, result.status)
        verify { accountRepository.save(any()) }
    }

    @Test
    fun `updateEmail should update email and save`() {
        val account = spyk(Account(accountKey = "key1", email = "old@test.com"))
        every { accountRepository.findByAccountKey("key1") } returns account
        every { accountRepository.save(account) } returns account

        accountService.updateEmail("key1", "new@test.com")

        assertEquals("new@test.com", account.email) // Entity test confirms logic, here we confirm orchestration
        verify { account.updateEmail("new@test.com") }
        verify { accountRepository.save(account) }
    }

    @Test
    fun `updateEmail should throw if account not found`() {
        every { accountRepository.findByAccountKey("unknown") } returns null

        assertThrows<NoSuchElementException> {
            accountService.updateEmail("unknown", "email@test.com")
        }
    }

    @Test
    fun `deleteAccount should mark as deleted`() {
        val account = spyk(Account(accountKey = "key1", email = "test@test.com"))
        every { accountRepository.findByAccountKey("key1") } returns account
        every { accountRepository.save(account) } returns account

        accountService.deleteAccount("key1")

        verify { account.markAsDeleted() }
        verify { accountRepository.save(account) }
    }

    @Test
    fun `markAppleDeleted should mark as apple deleted`() {
        val account = spyk(Account(accountKey = "key1", email = "test@test.com"))
        val eventType = "MAIN_ACCOUNT_DELETED"
        every { accountRepository.findByAccountKey("key1") } returns account
        every { accountRepository.save(account) } returns account

        accountService.markAppleDeleted("key1", eventType)

        verify { account.markAsAppleDeleted(eventType) }
        verify { accountRepository.save(account) }
    }
}
