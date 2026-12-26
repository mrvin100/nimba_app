package com.nimba.financingnotice

import java.util.UUID

/**
 * The notification de financement module's public API. Other modules, and
 * this module's own web layer, go through it only.
 */
interface FinancingNoticeModuleApi {
    fun findByCase(creditCaseId: UUID): FinancingNoticeInfo?

    /** Generates the letter from the finalized PV. 409 if the PV is not FINAL yet, or one already exists. */
    fun create(command: SaveFinancingNoticeCommand): FinancingNoticeInfo

    /** Edits the letter's own data (reference, date, recipient, signatories); 404 if none was generated. */
    fun update(command: SaveFinancingNoticeCommand): FinancingNoticeInfo
}
