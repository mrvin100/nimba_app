package com.nimba.followup

import com.nimba.TestcontainersConfiguration
import com.nimba.amortizationschedule.internal.AmortizationSchedule
import com.nimba.amortizationschedule.internal.AmortizationScheduleLine
import com.nimba.amortizationschedule.internal.AmortizationScheduleRepository
import com.nimba.analysissheet.AnalysisSheetModuleApi
import com.nimba.analysissheet.CreateAnalysisSheetCommand
import com.nimba.creditcase.ContractType
import com.nimba.creditcase.CreateCreditCaseCommand
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.ProductType
import com.nimba.creditcase.UpdateConditionsDeBanqueCommand
import com.nimba.fmp.CreateFmpCommand
import com.nimba.fmp.FmpModuleApi
import com.nimba.followup.internal.FollowUpDossierPieces
import com.nimba.followup.internal.FollowUpService
import com.nimba.guarantee.CreateGuaranteeCommand
import com.nimba.guarantee.GuaranteeKind
import com.nimba.guarantee.GuaranteeModuleApi
import com.nimba.identity.Department
import com.nimba.identity.internal.UserRepository
import com.nimba.pv.CreatePvCommand
import com.nimba.pv.PvModuleApi
import com.nimba.seedMember
import com.nimba.workflow.WorkflowAction
import com.nimba.workflow.WorkflowStatus
import com.nimba.workflow.internal.WorkflowService
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class)
@SpringBootTest(properties = ["nimba.storage.backend=filesystem", "nimba.storage.root=build/test-objects/followup"])
class FollowUpModuleTest(
    @Autowired private val followUp: FollowUpService,
    @Autowired private val dossierPieces: FollowUpDossierPieces,
    @Autowired private val pvs: PvModuleApi,
    @Autowired private val fmps: FmpModuleApi,
    @Autowired private val creditCases: CreditCaseModuleApi,
    @Autowired private val clients: com.nimba.client.ClientModuleApi,
    @Autowired private val analysisSheets: AnalysisSheetModuleApi,
    @Autowired private val guarantees: GuaranteeModuleApi,
    @Autowired private val schedules: AmortizationScheduleRepository,
    @Autowired private val workflow: WorkflowService,
    @Autowired private val users: UserRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
) {
    private class Dossier(
        val caseId: UUID,
        val dri: UUID,
        val dcm: UUID,
    )

    private fun memberId(
        prefix: String,
        department: Department,
    ): UUID = requireNotNull(seedMember(users, passwordEncoder, "$prefix-${UUID.randomUUID()}@banque.test", department).id)

    private val today: LocalDate = LocalDate.now()

    private fun line(
        numero: String,
        date: LocalDate,
        capitalRestantDu: String,
    ) = AmortizationScheduleLine(
        numeroEcheance = numero,
        dateEcheance = date,
        interet = BigDecimal("100.0000"),
        equipement = BigDecimal("900.0000"),
        assurance = BigDecimal.ZERO,
        tracking = BigDecimal.ZERO,
        immatriculation = BigDecimal.ZERO,
        capital = BigDecimal("900.0000"),
        loyerHt = BigDecimal("1000.0000"),
        taxes = BigDecimal.ZERO,
        loyerTtc = BigDecimal("1000.0000"),
        capitalRestantDu = BigDecimal(capitalRestantDu),
    )

    /** A dossier approved by the comité with its PV finalized by the DCM. */
    private fun dossierWithFinalPv(contractType: ContractType = ContractType.AVEC_CONTRAT): Dossier {
        val dri = memberId("fu-dri", Department.DRI)
        val dcm = memberId("fu-dcm", Department.DCM)
        val drc = memberId("fu-drc", Department.DRC)
        val comite1 = memberId("fu-comite1", Department.COMITE)
        val comite2 = memberId("fu-comite2", Department.COMITE)
        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        com.nimba.seedClient(clients, "Client suivi"),
                        ProductType.LEASING,
                        "GNF",
                        dri,
                        contractType = contractType,
                    ),
                ).id
        schedules.saveAndFlush(
            AmortizationSchedule(caseId, 1, "echeancier.csv", dri).apply {
                addLine(line("1", today.minusMonths(1), "900.0000"))
                addLine(line("2", today.plusMonths(1), "0.0000"))
            },
        )
        analysisSheets.create(CreateAnalysisSheetCommand(caseId, dri))
        analysisSheets.publish(caseId)
        creditCases.updateConditionsDeBanque(caseId, UpdateConditionsDeBanqueCommand(tauxInteretPct = BigDecimal("9.5")))
        guarantees.create(CreateGuaranteeCommand(caseId, GuaranteeKind.DETENUE, "Nantissement du matériel", dri))
        guarantees.create(CreateGuaranteeCommand(caseId, GuaranteeKind.A_RECUEILLIR, "Caution personnelle de test", dri))
        com.nimba.completeForSubmission(creditCases, guarantees, caseId, dri)
        workflow.act(caseId, dri, WorkflowAction.SUBMIT, null)
        workflow.act(caseId, dcm, WorkflowAction.APPROVE, null)
        workflow.act(caseId, drc, WorkflowAction.APPROVE, null)
        workflow.act(caseId, dcm, WorkflowAction.SEND_TO_COMITE, null)
        workflow.act(caseId, comite1, WorkflowAction.APPROVE, null)
        workflow.act(caseId, comite2, WorkflowAction.APPROVE, null)
        pvs.create(CreatePvCommand(caseId, dcm, today))
        pvs.finalize(caseId, dcm)
        return Dossier(caseId, dri, dcm)
    }

    private fun scanAll(dossier: Dossier) {
        followUp.state(dossier.caseId, dossier.dri).pieces.filterNot { it.received }.forEach {
            followUp.attachScan(dossier.caseId, it.id, "scan ${it.position}.pdf", "application/pdf", byteArrayOf(1, 2, 3), dossier.dri)
        }
    }

    private fun assertStatus(
        expected: HttpStatus,
        block: () -> Unit,
    ) {
        val error = assertFailsWith<ResponseStatusException> { block() }
        assertEquals(expected.value(), error.statusCode.value())
    }

    @Test
    fun `finalizing the PV opens the signature with the default pieces`() {
        val dossier = dossierWithFinalPv()

        val state = followUp.state(dossier.caseId, dossier.dri)
        assertEquals(WorkflowStatus.EN_SIGNATURE, state.status)
        assertEquals(
            listOf(
                "Notification de financement signée « lu et approuvé » par le client",
                "Contrat de leasing signé",
                "Traites signées",
                "Garantie à recueillir : Caution personnelle de test",
                "Justificatif du paiement du premier loyer",
            ),
            state.pieces.map { it.label },
        )
        assertTrue(state.canEditPieces)
        assertFalse(state.canDeclareSigned)
        assertEquals(5, state.missingScans.size)
        assertFalse(followUp.state(dossier.caseId, dossier.dcm).canEditPieces)
    }

    @Test
    fun `a dossier without contract does not ask for a signed contract`() {
        val dossier = dossierWithFinalPv(ContractType.SANS_CONTRAT)

        assertFalse(followUp.state(dossier.caseId, dossier.dri).pieces.any { it.label == "Contrat de leasing signé" })
    }

    @Test
    fun `the DRI shapes the list and declares the dossier signed once every scan is in`() {
        val dossier = dossierWithFinalPv()
        val caseId = dossier.caseId

        assertStatus(HttpStatus.CONFLICT) { followUp.declareSigned(caseId, dossier.dri) }

        followUp.addPiece(caseId, "  Assurance du matériel  ")
        val added = followUp.state(caseId, dossier.dri).pieces.last()
        assertEquals("Assurance du matériel", added.label)
        assertEquals(6, added.position)
        followUp.renamePiece(caseId, added.id, "Attestation d'assurance")
        assertEquals(
            "Attestation d'assurance",
            followUp
                .state(caseId, dossier.dri)
                .pieces
                .last()
                .label,
        )
        assertStatus(HttpStatus.BAD_REQUEST) { followUp.renamePiece(caseId, added.id, "   ") }
        followUp.deletePiece(caseId, added.id)
        assertEquals(5, followUp.state(caseId, dossier.dri).pieces.size)

        val first = followUp.state(caseId, dossier.dri).pieces.first()
        followUp.attachScan(caseId, first.id, "ancien.pdf", "application/pdf", byteArrayOf(9), dossier.dri)
        followUp.attachScan(caseId, first.id, "notification.pdf", "application/pdf", byteArrayOf(4, 5), dossier.dri)
        val file = followUp.readScan(caseId, first.id)
        assertEquals("notification.pdf", file.fileName)
        assertContentEquals(byteArrayOf(4, 5), file.bytes)
        followUp.removeScan(caseId, first.id)
        assertFalse(
            followUp
                .state(caseId, dossier.dri)
                .pieces
                .first()
                .received,
        )
        assertStatus(HttpStatus.NOT_FOUND) { followUp.readScan(caseId, first.id) }
        assertStatus(HttpStatus.BAD_REQUEST) {
            followUp.attachScan(caseId, first.id, "vide.pdf", "application/pdf", byteArrayOf(), dossier.dri)
        }
        assertStatus(HttpStatus.NOT_FOUND) { followUp.renamePiece(caseId, UUID.randomUUID(), "Inconnue") }

        scanAll(dossier)
        val ready = followUp.state(caseId, dossier.dri)
        assertTrue(ready.canDeclareSigned)
        assertNotNull(ready.pieces.first().receivedByName)
        followUp.declareSigned(caseId, dossier.dri)

        val signed = followUp.state(caseId, dossier.dcm)
        assertEquals(WorkflowStatus.SIGNE, signed.status)
        assertTrue(signed.canReview)
        assertFalse(signed.canConfirmSetup)
        assertStatus(HttpStatus.CONFLICT) { followUp.addPiece(caseId, "Trop tard") }
        assertEquals(5, dossierPieces.pieces(caseId).count { it.complete && it.files.size == 1 })
    }

    @Test
    fun `the DCM can send the pieces back, then confirms the mise en place and closes`() {
        val dossier = dossierWithFinalPv()
        val caseId = dossier.caseId
        scanAll(dossier)
        followUp.declareSigned(caseId, dossier.dri)

        assertStatus(HttpStatus.BAD_REQUEST) { followUp.returnForCorrection(caseId, dossier.dcm, " ") }
        followUp.returnForCorrection(caseId, dossier.dcm, "La traite n° 3 n'est pas signée")
        assertEquals(WorkflowStatus.EN_SIGNATURE, followUp.state(caseId, dossier.dri).status)
        assertStatus(HttpStatus.CONFLICT) { followUp.returnForCorrection(caseId, dossier.dcm, "Encore") }
        followUp.declareSigned(caseId, dossier.dri)

        assertStatus(HttpStatus.CONFLICT) { followUp.confirmSetup(caseId, dossier.dcm, today) }
        fmps.create(CreateFmpCommand(caseId, dossier.dcm, "PRET-TEST-1", null))
        assertTrue(followUp.state(caseId, dossier.dcm).canConfirmSetup)
        assertStatus(HttpStatus.BAD_REQUEST) { followUp.confirmSetup(caseId, dossier.dcm, today.plusDays(1)) }
        assertStatus(HttpStatus.FORBIDDEN) { followUp.confirmSetup(caseId, dossier.dri, today) }
        followUp.confirmSetup(caseId, dossier.dcm, today)

        val running = followUp.state(caseId, dossier.dri)
        assertEquals(WorkflowStatus.EN_COURS, running.status)
        assertEquals(today, running.miseEnPlace?.date)
        val repayment = requireNotNull(running.repayment)
        assertEquals(2, repayment.echeancesTotal)
        assertEquals(1, repayment.echeancesEchues)
        assertEquals("2", repayment.prochaineEcheance?.numero)
        assertEquals(0, BigDecimal("900").compareTo(repayment.capitalRestantDu))
        assertFalse(running.canClose)
        assertTrue(followUp.state(caseId, dossier.dcm).canClose)

        assertStatus(HttpStatus.BAD_REQUEST) { followUp.close(caseId, dossier.dcm, today, "  ") }
        assertStatus(HttpStatus.BAD_REQUEST) { followUp.close(caseId, dossier.dcm, today.minusDays(1), "Soldé") }
        followUp.close(caseId, dossier.dcm, today, "Crédit soldé, matériel transféré")

        val closed = followUp.state(caseId, dossier.dcm)
        assertEquals(WorkflowStatus.CLOTURE, closed.status)
        assertEquals("Crédit soldé, matériel transféré", closed.cloture?.note)
        assertNotNull(closed.repayment)
        val timeline = workflow.state(caseId, dossier.dcm).timeline.map { it.action }
        assertEquals(
            listOf(WorkflowAction.OPEN_SIGNATURE, WorkflowAction.DECLARE_SIGNED, WorkflowAction.REQUEST_CHANGES),
            timeline.dropWhile { it != WorkflowAction.OPEN_SIGNATURE }.take(3),
        )
        assertEquals(WorkflowAction.CLOSE, timeline.last())
    }

    @Test
    fun `the follow-up stages are refused on the generic workflow endpoint`() {
        val dossier = dossierWithFinalPv()

        val error =
            assertFailsWith<ResponseStatusException> {
                workflow.actFromEndpoint(dossier.caseId, dossier.dri, WorkflowAction.DECLARE_SIGNED, null)
            }
        assertEquals(HttpStatus.CONFLICT.value(), error.statusCode.value())
        assertEquals("Cette étape se fait depuis l'onglet « Après comité » du dossier.", workflow.state(dossier.caseId, dossier.dri).hint)
    }

    @Test
    fun `the signature cannot be opened twice and the follow-up is purged with its case`() {
        val dossier = dossierWithFinalPv()
        assertStatus(HttpStatus.CONFLICT) { followUp.openSignature(dossier.caseId, dossier.dcm) }
        scanAll(dossier)

        followUp.purge(dossier.caseId)

        assertTrue(followUp.piecesOf(dossier.caseId).isEmpty())
        assertNull(followUp.state(dossier.caseId, dossier.dri).miseEnPlace)
    }
}
