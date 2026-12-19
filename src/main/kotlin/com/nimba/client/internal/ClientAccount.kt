package com.nimba.client.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** One of a client's bank accounts, picked on its credit cases and caution dossiers. */
@Entity
@Table(name = "client_account")
class ClientAccount(
    @Column(name = "client_id", nullable = false)
    val clientId: UUID,
    @Column(name = "numero", nullable = false)
    val numero: String,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now()
}
