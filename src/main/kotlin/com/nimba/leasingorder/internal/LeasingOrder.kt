package com.nimba.leasingorder.internal

import com.nimba.leasingorder.LeasingOrderKind
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** A dossier's bon de commande or bon à livrer: one row per kind and dossier. */
@Entity
@Table(name = "leasing_order")
class LeasingOrder(
    @Column(name = "credit_case_id", nullable = false, updatable = false)
    val creditCaseId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 20)
    val kind: LeasingOrderKind,
    @Column(name = "created_by", nullable = false, updatable = false)
    val createdBy: UUID,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(name = "materiel", nullable = false, columnDefinition = "TEXT")
    var materiel: String = ""

    @Column(name = "date_livraison")
    var dateLivraison: LocalDate? = null

    @Column(name = "prix_ttc", precision = 19, scale = 2)
    var prixTtc: BigDecimal? = null

    @Column(name = "conditions_reglement", columnDefinition = "TEXT")
    var conditionsReglement: String? = null

    @Column(name = "document_date", nullable = false)
    var documentDate: LocalDate = LocalDate.now()

    @Column(name = "signataire1_nom", nullable = false, length = 150)
    var signataire1Nom: String = ""

    @Column(name = "signataire1_titre", nullable = false, length = 150)
    var signataire1Titre: String = ""

    @Column(name = "signataire1_civilite", length = 20)
    var signataire1Civilite: String? = null

    @Column(name = "signataire2_nom", nullable = false, length = 150)
    var signataire2Nom: String = ""

    @Column(name = "signataire2_titre", nullable = false, length = 150)
    var signataire2Titre: String = ""

    @Column(name = "signataire2_civilite", length = 20)
    var signataire2Civilite: String? = null

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
}
