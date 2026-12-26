package com.nimba.leasingorder

import com.nimba.client.ClientInfo
import com.nimba.supplier.SupplierInfo
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** One of the two signatories « pour le Bailleur », chosen like a caution's. */
data class OrderSignatory(
    val nom: String,
    val titre: String,
    val civilite: String? = null,
)

/**
 * A dossier's bon de commande or bon à livrer. The letter's own data
 * (equipment line, delivery date, price, payment terms, date, signatories)
 * is stored on it; the parties are read live from their single entry: the
 * client record (locataire), the supplier referential (fournisseur) and the
 * dossier's leasing contract number.
 */
data class LeasingOrderInfo(
    val id: UUID,
    val creditCaseId: UUID,
    val kind: LeasingOrderKind,
    val materiel: String,
    val dateLivraison: LocalDate?,
    val prixTtc: BigDecimal?,
    val conditionsReglement: String?,
    val documentDate: LocalDate,
    val signataire1: OrderSignatory,
    val signataire2: OrderSignatory,
    val createdAt: Instant,
    val updatedAt: Instant,
    val caseNumber: String,
    val currency: String,
    val numeroContratLeasing: String?,
    val client: ClientInfo,
    val supplier: SupplierInfo?,
)

/**
 * Generates or edits a bon. [numeroContratLeasing] and [supplierId] are the
 * dossier's own values: a value given here replaces the dossier's (so the
 * fiche d'analyse and the other bon read it too), a blank one keeps it.
 */
data class SaveLeasingOrderCommand(
    val creditCaseId: UUID,
    val actorId: UUID,
    val kind: LeasingOrderKind,
    val numeroContratLeasing: String?,
    val supplierId: UUID?,
    val materiel: String,
    val dateLivraison: LocalDate?,
    val prixTtc: BigDecimal?,
    val conditionsReglement: String?,
    val documentDate: LocalDate,
    val signataire1: OrderSignatory,
    val signataire2: OrderSignatory,
)
