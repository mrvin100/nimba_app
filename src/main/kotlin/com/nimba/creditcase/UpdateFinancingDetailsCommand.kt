package com.nimba.creditcase

/**
 * Replaces a case's financing details (see [CreditCaseModuleApi.updateFinancingDetails]):
 * what the financing is for and how its guarantees are formalized. Both are
 * entered once and read by the fiche d'analyse, the notification and the FMP.
 */
data class UpdateFinancingDetailsCommand(
    val objetFinancement: String?,
    val conventionGaranties: GuaranteeConvention?,
)
