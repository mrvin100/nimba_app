package com.nimba.supplier.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "supplier")
class Supplier(
    @Column(name = "raison_sociale", nullable = false, length = 200)
    var raisonSociale: String,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(name = "forme_juridique", length = 100)
    var formeJuridique: String? = null

    @Column(name = "capital_social", length = 100)
    var capitalSocial: String? = null

    @Column(name = "siege_social", length = 300)
    var siegeSocial: String? = null

    @Column(name = "rccm", length = 100)
    var rccm: String? = null

    @Column(name = "representant_nom", length = 200)
    var representantNom: String? = null

    @Column(name = "representant_fonction", length = 100)
    var representantFonction: String? = null

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
}
