package com.nimba.financingnotice

import com.nimba.amortizationschedule.ScheduleSummary
import com.nimba.creditcase.ConditionsDeBanqueInfo
import com.nimba.creditcase.GuaranteeConvention
import com.nimba.pv.PvGuaranteeSnapshot
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** One of the letter's two signatories, chosen like a caution's (a known signatory, or typed by hand). */
data class NoticeSignatory(
    val nom: String,
    val titre: String,
    /** « Monsieur » / « Madame », or null when unknown (then simply omitted). */
    val civilite: String? = null,
)

/**
 * Read-only view of a case's notification de financement — the letter that
 * tells the client the committee's decision. Like the FMP, the decision itself
 * ([articulation], [garanties], [conditionsDeBanque]) is read from the case's
 * finalized PV, so the letter always matches what the committee approved. The
 * letter's own data ([reference], [noticeDate], the recipient's title and the
 * signatories) is entered on the notification; [objetFinancement] and
 * [conventionGaranties] are the dossier's own values, frozen when the letter
 * was generated or last edited.
 */
data class FinancingNoticeInfo(
    val id: UUID,
    val creditCaseId: UUID,
    val reference: String?,
    val noticeDate: LocalDate,
    val destinataireFonction: String,
    val destinataireCivilite: String?,
    val objetFinancement: String?,
    val conventionGaranties: GuaranteeConvention?,
    val signataire1: NoticeSignatory,
    val signataire2: NoticeSignatory,
    val createdBy: UUID,
    val createdAt: Instant,
    val updatedAt: Instant,
    val caseNumber: String,
    val clientName: String,
    val currency: String,
    val articulation: ScheduleSummary,
    val garanties: List<PvGuaranteeSnapshot>,
    val conditionsDeBanque: ConditionsDeBanqueInfo,
)
