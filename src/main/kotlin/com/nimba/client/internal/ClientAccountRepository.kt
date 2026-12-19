package com.nimba.client.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ClientAccountRepository : JpaRepository<ClientAccount, UUID> {
    fun findByClientIdOrderByCreatedAtAsc(clientId: UUID): List<ClientAccount>

    fun findByClientIdAndNumero(
        clientId: UUID,
        numero: String,
    ): ClientAccount?
}
