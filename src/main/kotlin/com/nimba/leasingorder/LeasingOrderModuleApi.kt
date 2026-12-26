package com.nimba.leasingorder

import java.util.UUID

/** The bons de commande / à livrer module's public API. */
interface LeasingOrderModuleApi {
    fun find(
        creditCaseId: UUID,
        kind: LeasingOrderKind,
    ): LeasingOrderInfo?

    /** Creates or replaces the bon of that kind. 409 until the PV is finalized; 404 for an unknown supplier. */
    fun save(command: SaveLeasingOrderCommand): LeasingOrderInfo
}
