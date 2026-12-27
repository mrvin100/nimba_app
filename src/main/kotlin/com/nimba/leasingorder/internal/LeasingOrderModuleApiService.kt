package com.nimba.leasingorder.internal

import com.nimba.client.ClientModuleApi
import com.nimba.client.getOrThrow
import com.nimba.creditcase.CreditCaseInfo
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.UpdateFinancingDetailsCommand
import com.nimba.creditcase.getOrThrow
import com.nimba.leasingorder.LeasingOrderInfo
import com.nimba.leasingorder.LeasingOrderKind
import com.nimba.leasingorder.LeasingOrderModuleApi
import com.nimba.leasingorder.OrderSignatory
import com.nimba.leasingorder.SaveLeasingOrderCommand
import com.nimba.pv.PvModuleApi
import com.nimba.pv.PvStatus
import com.nimba.supplier.SupplierModuleApi
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.UUID

@Service
class LeasingOrderModuleApiService(
    private val orders: LeasingOrderRepository,
    private val creditCases: CreditCaseModuleApi,
    private val clients: ClientModuleApi,
    private val suppliers: SupplierModuleApi,
    private val pvs: PvModuleApi,
) : LeasingOrderModuleApi {
    @Transactional(readOnly = true)
    override fun find(
        creditCaseId: UUID,
        kind: LeasingOrderKind,
    ): LeasingOrderInfo? {
        val order = orders.findByCreditCaseIdAndKind(creditCaseId, kind) ?: return null
        return order.toInfo(creditCases.getOrThrow(creditCaseId))
    }

    @Transactional
    override fun save(command: SaveLeasingOrderCommand): LeasingOrderInfo {
        creditCases.getOrThrow(command.creditCaseId)
        val pv = pvs.findByCase(command.creditCaseId)
        if (pv == null || pv.status != PvStatus.FINAL) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Le PV doit être finalisé avant de générer les bons de commande et à livrer")
        }
        command.supplierId?.let {
            suppliers.findById(it) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Fournisseur introuvable")
        }
        val case = syncDossier(command)
        val order =
            orders.findByCreditCaseIdAndKind(command.creditCaseId, command.kind)
                ?: LeasingOrder(command.creditCaseId, command.kind, command.actorId)
        order.materiel = command.materiel.trim()
        order.dateLivraison = command.dateLivraison
        order.prixTtc = command.prixTtc
        order.conditionsReglement = if (command.kind == LeasingOrderKind.BON_COMMANDE) command.conditionsReglement.clean() else null
        order.documentDate = command.documentDate
        order.signataire1Nom = command.signataire1.nom.trim()
        order.signataire1Titre = command.signataire1.titre.trim()
        order.signataire1Civilite = command.signataire1.civilite.clean()
        order.signataire2Nom = command.signataire2.nom.trim()
        order.signataire2Titre = command.signataire2.titre.trim()
        order.signataire2Civilite = command.signataire2.civilite.clean()
        order.updatedAt = Instant.now()
        return orders.save(order).toInfo(case)
    }

    /** The contract number and the supplier live on the dossier: one entry, read by both bons and the FA. */
    private fun syncDossier(command: SaveLeasingOrderCommand): CreditCaseInfo {
        val case = creditCases.getOrThrow(command.creditCaseId)
        val numero = command.numeroContratLeasing.clean() ?: case.numeroContratLeasing
        val supplierId = command.supplierId ?: case.supplierId
        if (numero == case.numeroContratLeasing && supplierId == case.supplierId) return case
        return creditCases.updateFinancingDetails(
            case.id,
            UpdateFinancingDetailsCommand(case.objetFinancement, case.conventionGaranties, supplierId, numero),
        )
    }

    private fun LeasingOrder.toInfo(case: CreditCaseInfo): LeasingOrderInfo =
        LeasingOrderInfo(
            id = requireNotNull(id),
            creditCaseId = creditCaseId,
            kind = kind,
            materiel = materiel,
            dateLivraison = dateLivraison,
            prixTtc = prixTtc,
            conditionsReglement = conditionsReglement,
            documentDate = documentDate,
            signataire1 = OrderSignatory(signataire1Nom, signataire1Titre, signataire1Civilite),
            signataire2 = OrderSignatory(signataire2Nom, signataire2Titre, signataire2Civilite),
            createdAt = createdAt,
            updatedAt = updatedAt,
            caseNumber = case.caseNumber,
            currency = case.currency,
            numeroContratLeasing = case.numeroContratLeasing,
            client = clients.getOrThrow(case.clientId),
            supplier = case.supplierId?.let { suppliers.findById(it) },
        )
}

private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
