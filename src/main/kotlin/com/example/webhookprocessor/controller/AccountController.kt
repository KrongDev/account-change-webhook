package com.example.webhookprocessor.controller

import com.example.webhookprocessor.domain.model.AccountResponse
import com.example.webhookprocessor.service.AccountService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.format.DateTimeFormatter

@RestController
@RequestMapping("/accounts")
class AccountController(
    private val accountService: AccountService
) {
    @GetMapping("/{accountKey}")
    fun getAccount(@PathVariable accountKey: String): ResponseEntity<AccountResponse> {
        val account = accountService.getAccount(accountKey) 
            ?: throw NoSuchElementException("Account not found")
        
        return ResponseEntity.ok(
            AccountResponse(
                accountKey = account.accountKey,
                email = account.email,
                status = account.status.name,
                createdAt = account.createdAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                updatedAt = account.updatedAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            )
        )
    }
}
