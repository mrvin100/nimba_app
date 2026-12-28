package com.nimba.followup.internal

import com.nimba.creditcase.CreditCaseDeleted
import com.nimba.pv.PvFinalized
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * Opens the signature step when the DCM finalizes the PV, and purges the
 * follow-up with its case. Both run synchronously inside the publishing
 * transaction, so a PV is never final while its dossier is still waiting at
 * APPROUVE.
 */
@Component
class FollowUpListeners(
    private val followUp: FollowUpService,
) {
    @EventListener
    fun onPvFinalized(event: PvFinalized) {
        followUp.openSignature(event.creditCaseId, event.finalizedBy)
    }

    @EventListener
    fun onCaseDeleted(event: CreditCaseDeleted) {
        followUp.purge(event.creditCaseId)
    }
}
