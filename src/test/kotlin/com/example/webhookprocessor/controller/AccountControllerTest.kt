package com.example.webhookprocessor.controller

import com.example.webhookprocessor.domain.entity.Account
import com.example.webhookprocessor.domain.model.AccountStatus
import com.example.webhookprocessor.service.AccountService
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.mock.mockito.MockBean
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest
@AutoConfigureMockMvc
class AccountControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockBean
    private lateinit var accountService: AccountService

    @Test
    fun `getAccount returns 200 and account details when found`() {
        val account = Account(accountKey = "k1", email = "t@t.com", status = AccountStatus.ACTIVE.name)
        given(accountService.getAccount("k1")).willReturn(account)

        mockMvc.perform(get("/accounts/k1")
            .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.accountKey").value("k1"))
            .andExpect(jsonPath("$.email").value("t@t.com"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
    }

    @Test
    fun `getAccount returns 404 when not found`() {
        given(accountService.getAccount("unknown")).willReturn(null)

        mockMvc.perform(get("/accounts/unknown")
            .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNotFound)
    }
}
