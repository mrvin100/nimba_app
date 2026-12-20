package com.nimba.scoring.internal

import com.nimba.creditcase.CreditCaseDeleted
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/** Purges a case's scorings when an administrator deletes the case. */
@Component
class DrcScorePurgeListener(
    private val scores: DrcScoreRepository,
) {
    @EventListener
    @Transactional
    fun purge(event: CreditCaseDeleted) {
        scores.deleteByCreditCaseId(event.creditCaseId)
    }
}
