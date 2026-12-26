package com.nimba.fmp.internal

import com.nimba.creditcase.CreditCaseInfo
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.UpdateFinancingDetailsCommand
import com.nimba.creditcase.getOrThrow
import com.nimba.fmp.CreateFmpCommand
import com.nimba.fmp.FmpInfo
import com.nimba.fmp.FmpModuleApi
import com.nimba.identity.IdentityModuleApi
import com.nimba.pv.PvInfo
import com.nimba.pv.PvModuleApi
import com.nimba.pv.PvStatus
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

@Service
class FmpModuleApiService(
    private val fmps: FmpRepository,
    private val creditCases: CreditCaseModuleApi,
    private val pvs: PvModuleApi,
    private val identity: IdentityModuleApi,
) : FmpModuleApi {
    @Transactional(readOnly = true)
    override fun findByCase(creditCaseId: UUID): FmpInfo? {
        val fmp = fmps.findByCreditCaseId(creditCaseId) ?: return null
        val case = creditCases.getOrThrow(creditCaseId)
        val pv = requireNotNull(pvs.findByCase(creditCaseId)) { "A generated FMP always has a finalized PV" }
        return fmp.toInfo(case, pv)
    }

    @Transactional
    override fun create(command: CreateFmpCommand): FmpInfo {
        val case = creditCases.getOrThrow(command.creditCaseId)
        val pv = pvs.findByCase(command.creditCaseId)
        if (pv == null || pv.status != PvStatus.FINAL) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Le PV doit être finalisé avant de générer la fiche de mise en place",
            )
        }
        if (fmps.existsByCreditCaseId(command.creditCaseId)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Une fiche de mise en place existe déjà pour ce dossier")
        }
        // The objet is the dossier's own entry (also read by the FA and the notification):
        // a value typed here replaces it, a blank one keeps it.
        val typedObjet = command.objetFinancement?.trim()?.takeIf { it.isNotBlank() }
        if (typedObjet != null && typedObjet != case.objetFinancement) {
            creditCases.updateFinancingDetails(
                case.id,
                UpdateFinancingDetailsCommand(typedObjet, case.conventionGaranties, case.supplierId, case.numeroContratLeasing),
            )
        }
        val saved =
            fmps.save(
                Fmp(
                    creditCaseId = command.creditCaseId,
                    createdBy = command.createdBy,
                    numeroPret = command.numeroPret,
                    garantieRef = command.garantieRef?.takeIf { it.isNotBlank() },
                    objetFinancement = typedObjet ?: case.objetFinancement,
                ),
            )
        return saved.toInfo(case, pv)
    }

    private fun Fmp.toInfo(
        case: CreditCaseInfo,
        pv: PvInfo,
    ): FmpInfo {
        val snapshot = requireNotNull(pv.snapshot) { "A FINAL PV always carries a snapshot" }
        val creator = identity.findUser(case.createdBy)
        return FmpInfo(
            id = requireNotNull(id),
            creditCaseId = creditCaseId,
            numeroPret = numeroPret,
            garantieRef = garantieRef,
            objetFinancement = objetFinancement,
            createdBy = createdBy,
            createdAt = createdAt,
            caseNumber = case.caseNumber,
            clientName = case.clientName,
            accountNumber = case.accountNumber,
            gfcEnCharge = "DRI/${initialsOf(creator?.fullName)}",
            identite = snapshot.identite,
            articulation = snapshot.articulation,
            garanties = snapshot.garanties,
            conditionsDeBanque = snapshot.conditionsDeBanque,
        )
    }
}

/** "Mamadou Diallo" → "MD"; falls back to a dash when the creator has no resolvable name. */
private fun initialsOf(fullName: String?): String =
    fullName
        ?.trim()
        ?.split(Regex("\\s+"))
        ?.mapNotNull { it.firstOrNull()?.uppercaseChar() }
        ?.joinToString("")
        ?.takeIf { it.isNotEmpty() }
        ?: "—"
