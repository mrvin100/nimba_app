package com.nimba.creditcase

import java.util.UUID

/**
 * Replaces a case's financing details (see [CreditCaseModuleApi.updateFinancingDetails]):
 * what the financing is for and how its guarantees are formalized. Both are
 * entered once and read by the fiche d'analyse, the notification and the FMP.
 */
data class UpdateFinancingDetailsCommand(
    val objetFinancement: String?,
    val conventionGaranties: GuaranteeConvention?,
    /** The equipment's supplier, from the supplier referential (printed by the FA, the BC and the BAL). */
    val supplierId: UUID? = null,
    /** The leasing contract's number, printed as « CONTRAT DE LEASING N° … » on the BC and the BAL. */
    val numeroContratLeasing: String? = null,
)
