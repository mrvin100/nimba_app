package com.nimba.pv

import java.util.UUID

/**
 * Published, inside the finalizing transaction, when a case's PV is locked. The
 * follow-up module reacts by opening the collection of the client's signed pieces,
 * so the PV module never depends on it.
 */
data class PvFinalized(
    val creditCaseId: UUID,
    val finalizedBy: UUID,
)
