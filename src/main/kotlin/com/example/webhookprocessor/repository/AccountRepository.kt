package com.example.webhookprocessor.repository

import com.example.webhookprocessor.domain.entity.Account
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface AccountRepository : JpaRepository<Account, Long> {
    fun findByAccountKey(accountKey: String): Account?
    fun existsByAccountKey(accountKey: String): Boolean
}
