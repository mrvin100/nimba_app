package com.nimba.financingnotice.internal

import com.nimba.creditcase.CreditCaseInfo
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.UpdateFinancingDetailsCommand
import com.nimba.creditcase.getOrThrow
import com.nimba.financingnotice.FinancingNoticeInfo
import com.nimba.financingnotice.FinancingNoticeModuleApi
import com.nimba.financingnotice.NoticeSignatory
import com.nimba.financingnotice.SaveFinancingNoticeCommand
import com.nimba.pv.PvInfo
import com.nimba.pv.PvModuleApi
import com.nimba.pv.PvStatus
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.UUID

@Service
class FinancingNoticeModuleApiService(
    private val notices: FinancingNoticeRepository,
    private val creditCases: CreditCaseModuleApi,
    private val pvs: PvModuleApi,
) : FinancingNoticeModuleApi {
    @Transactional(readOnly = true)
    override fun findByCase(creditCaseId: UUID): FinancingNoticeInfo? {
        val notice = notices.findByCreditCaseId(creditCaseId) ?: return null
        val case = creditCases.getOrThrow(creditCaseId)
        val pv = requireNotNull(pvs.findByCase(creditCaseId)) { "A generated notification always has a finalized PV" }
        return notice.toInfo(case, pv)
    }

    @Transactional
    override fun create(command: SaveFinancingNoticeCommand): FinancingNoticeInfo {
        creditCases.getOrThrow(command.creditCaseId)
        val pv = finalPv(command.creditCaseId)
        if (notices.existsByCreditCaseId(command.creditCaseId)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Une notification de financement existe déjà pour ce dossier")
        }
        val case = syncFinancingDetails(command)
        val saved =
            notices.save(
                FinancingNotice(
                    creditCaseId = command.creditCaseId,
                    createdBy = command.actorId,
                    reference = command.reference.clean(),
                    noticeDate = command.noticeDate,
                    destinataireFonction = command.destinataireFonction.trim(),
                    destinataireCivilite = command.destinataireCivilite.clean(),
                    objetFinancement = case.objetFinancement,
                    conventionGaranties = case.conventionGaranties,
                    signataire1Nom = command.signataire1.nom.trim(),
                    signataire1Titre = command.signataire1.titre.trim(),
                    signataire1Civilite = command.signataire1.civilite.clean(),
                    signataire2Nom = command.signataire2.nom.trim(),
                    signataire2Titre = command.signataire2.titre.trim(),
                    signataire2Civilite = command.signataire2.civilite.clean(),
                ),
            )
        return saved.toInfo(case, pv)
    }

    @Transactional
    override fun update(command: SaveFinancingNoticeCommand): FinancingNoticeInfo {
        val notice =
            notices.findByCreditCaseId(command.creditCaseId)
                ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune notification de financement pour ce dossier")
        val pv = finalPv(command.creditCaseId)
        val case = syncFinancingDetails(command)
        notice.reference = command.reference.clean()
        notice.noticeDate = command.noticeDate
        notice.destinataireFonction = command.destinataireFonction.trim()
        notice.destinataireCivilite = command.destinataireCivilite.clean()
        notice.objetFinancement = case.objetFinancement
        notice.conventionGaranties = case.conventionGaranties
        notice.signataire1Nom = command.signataire1.nom.trim()
        notice.signataire1Titre = command.signataire1.titre.trim()
        notice.signataire1Civilite = command.signataire1.civilite.clean()
        notice.signataire2Nom = command.signataire2.nom.trim()
        notice.signataire2Titre = command.signataire2.titre.trim()
        notice.signataire2Civilite = command.signataire2.civilite.clean()
        notice.updatedAt = Instant.now()
        return notice.toInfo(case, pv)
    }

    private fun finalPv(creditCaseId: UUID): PvInfo {
        val pv = pvs.findByCase(creditCaseId)
        if (pv == null || pv.status != PvStatus.FINAL) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Le PV doit être finalisé avant de générer la notification de financement",
            )
        }
        return pv
    }

    /**
     * The objet and the convention live on the dossier: one entry, read by the
     * fiche d'analyse, this letter and the FMP. A value typed here replaces the
     * dossier's; a blank one keeps it.
     */
    private fun syncFinancingDetails(command: SaveFinancingNoticeCommand): CreditCaseInfo {
        val case = creditCases.getOrThrow(command.creditCaseId)
        val objet = command.objetFinancement.clean() ?: case.objetFinancement
        val convention = command.conventionGaranties ?: case.conventionGaranties
        if (objet == case.objetFinancement && convention == case.conventionGaranties) return case
        return creditCases.updateFinancingDetails(
            case.id,
            UpdateFinancingDetailsCommand(objet, convention, case.supplierId, case.numeroContratLeasing),
        )
    }

    private fun FinancingNotice.toInfo(
        case: CreditCaseInfo,
        pv: PvInfo,
    ): FinancingNoticeInfo {
        val snapshot = requireNotNull(pv.snapshot) { "A FINAL PV always carries a snapshot" }
        return FinancingNoticeInfo(
            id = requireNotNull(id),
            creditCaseId = creditCaseId,
            reference = reference,
            noticeDate = noticeDate,
            destinataireFonction = destinataireFonction,
            destinataireCivilite = destinataireCivilite,
            objetFinancement = objetFinancement,
            conventionGaranties = conventionGaranties,
            signataire1 = NoticeSignatory(signataire1Nom, signataire1Titre, signataire1Civilite),
            signataire2 = NoticeSignatory(signataire2Nom, signataire2Titre, signataire2Civilite),
            createdBy = createdBy,
            createdAt = createdAt,
            updatedAt = updatedAt,
            caseNumber = case.caseNumber,
            clientName = case.clientName,
            currency = case.currency,
            articulation = snapshot.articulation,
            garanties = snapshot.garanties,
            conditionsDeBanque = snapshot.conditionsDeBanque,
        )
    }
}

private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
