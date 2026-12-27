package com.nimba.leasingorder.internal

import com.nimba.creditcase.CreditCaseDeleted
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** Purges a case's bons de commande et à livrer when an administrator deletes the case. */
@Component
class LeasingOrderPurgeListener(
    private val orders: LeasingOrderRepository,
) {
    @EventListener
    fun purge(event: CreditCaseDeleted) {
        orders.deleteByCreditCaseId(event.creditCaseId)
    }
}
