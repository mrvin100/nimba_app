package com.nimba.client

import com.nimba.TestcontainersConfiguration
import com.nimba.creditcase.ContractType
import com.nimba.creditcase.CreateCreditCaseCommand
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.ProductType
import com.nimba.identity.Department
import com.nimba.identity.internal.UserRepository
import com.nimba.seedClient
import com.nimba.seedMember
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.web.server.ResponseStatusException
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class ClientAccountTest(
    @Autowired private val clients: ClientModuleApi,
    @Autowired private val creditCases: CreditCaseModuleApi,
    @Autowired private val users: UserRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
) {
    private fun driMemberId(): UUID {
        val email = "acct-dri-${UUID.randomUUID()}@banque.test"
        return requireNotNull(seedMember(users, passwordEncoder, email, Department.DRI).id)
    }

    @Test
    fun `an account is added once, trimmed, and can be removed`() {
        val clientId = seedClient(clients, "Client comptes")

        clients.addAccount(clientId, " 0102386501-90 ")
        clients.addAccount(clientId, "0102386501-90")
        clients.addAccount(clientId, "   ")
        assertEquals(listOf("0102386501-90", "0102386501-91"), clients.addAccount(clientId, "0102386501-91"))

        assertEquals(listOf("0102386501-91"), clients.removeAccount(clientId, "0102386501-90"))
        assertEquals(listOf("0102386501-91"), clients.accounts(clientId))
    }

    @Test
    fun `the number a credit case is opened against joins the client's accounts`() {
        val clientId = seedClient(clients, "Client dossier")
        val case =
            creditCases.createCase(
                CreateCreditCaseCommand(
                    clientId,
                    ProductType.LEASING,
                    "GNF",
                    driMemberId(),
                    contractType = ContractType.AVEC_CONTRAT,
                    accountNumber = "  0200000001-10 ",
                ),
            )

        assertEquals("0200000001-10", case.accountNumber)
        assertEquals(listOf("0200000001-10"), clients.accounts(clientId))
    }

    @Test
    fun `accounts of an unknown client are a 404`() {
        assertFailsWith<ResponseStatusException> { clients.accounts(UUID.randomUUID()) }
    }
}
