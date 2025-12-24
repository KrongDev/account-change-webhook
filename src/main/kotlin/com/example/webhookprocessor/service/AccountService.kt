package com.example.webhookprocessor.service

import com.example.webhookprocessor.domain.entity.Account
import com.example.webhookprocessor.repository.AccountRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class AccountService(
    private val accountRepository: AccountRepository
) {
    @Transactional(readOnly = true)
    fun getAccount(accountKey: String): Account? {
        return accountRepository.findByAccountKey(accountKey)
    }
    
    @Transactional
    fun getOrCreateAccount(accountKey: String, email: String): Account {
        return accountRepository.findByAccountKey(accountKey) 
            ?: accountRepository.save(Account(accountKey = accountKey, email = email))
    }
    
    @Transactional
    fun updateEmail(accountKey: String, newEmail: String) {
        val account = accountRepository.findByAccountKey(accountKey) 
            ?: throw NoSuchElementException("Account not found with key: $accountKey")
        account.updateEmail(newEmail)
        accountRepository.save(account)
    }
    
    @Transactional
    fun deleteAccount(accountKey: String) {
        val account = accountRepository.findByAccountKey(accountKey) 
            ?: throw NoSuchElementException("Account not found with key: $accountKey")
        account.markAsDeleted()
        accountRepository.save(account)
    }

    @Transactional
    fun markAppleDeleted(accountKey: String, eventType: String) {
        val account = accountRepository.findByAccountKey(accountKey) 
             ?: throw NoSuchElementException("Account not found with key: $accountKey")
        account.markAsAppleDeleted(eventType)
        accountRepository.save(account)
    }
}
