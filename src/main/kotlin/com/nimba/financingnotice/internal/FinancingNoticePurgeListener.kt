package com.nimba.financingnotice.internal

import com.nimba.creditcase.CreditCaseDeleted
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** Purges a case's notification de financement when an administrator deletes the case. */
@Component
class FinancingNoticePurgeListener(
    private val notices: FinancingNoticeRepository,
) {
    @EventListener
    fun purge(event: CreditCaseDeleted) {
        notices.deleteByCreditCaseId(event.creditCaseId)
    }
}
