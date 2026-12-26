package com.nimba.financingnotice

import com.nimba.creditcase.GuaranteeConvention
import java.time.LocalDate
import java.util.UUID

/**
 * Generates or edits a case's notification de financement (see
 * [FinancingNoticeModuleApi]). [objetFinancement] and [conventionGaranties]
 * are the dossier's own values: when given they replace the dossier's, so the
 * fiche d'analyse and the FMP read the same entry; when left blank the
 * dossier's current value is kept.
 */
data class SaveFinancingNoticeCommand(
    val creditCaseId: UUID,
    val actorId: UUID,
    val reference: String?,
    val noticeDate: LocalDate,
    val destinataireFonction: String,
    val destinataireCivilite: String?,
    val objetFinancement: String?,
    val conventionGaranties: GuaranteeConvention?,
    val signataire1: NoticeSignatory,
    val signataire2: NoticeSignatory,
)
