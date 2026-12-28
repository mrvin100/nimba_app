package com.nimba.financingnotice

import com.nimba.TestcontainersConfiguration
import com.nimba.amortizationschedule.internal.AmortizationSchedule
import com.nimba.amortizationschedule.internal.AmortizationScheduleLine
import com.nimba.amortizationschedule.internal.AmortizationScheduleRepository
import com.nimba.analysissheet.AnalysisSheetModuleApi
import com.nimba.analysissheet.CreateAnalysisSheetCommand
import com.nimba.creditcase.ContractType
import com.nimba.creditcase.CreateCreditCaseCommand
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.GuaranteeConvention
import com.nimba.creditcase.ProductType
import com.nimba.creditcase.UpdateConditionsDeBanqueCommand
import com.nimba.financingnotice.internal.FinancingNoticeDocxExportService
import com.nimba.fmp.CreateFmpCommand
import com.nimba.fmp.FmpModuleApi
import com.nimba.guarantee.CreateGuaranteeCommand
import com.nimba.guarantee.GuaranteeKind
import com.nimba.guarantee.GuaranteeModuleApi
import com.nimba.identity.Department
import com.nimba.identity.internal.UserRepository
import com.nimba.pv.CreatePvCommand
import com.nimba.pv.PvModuleApi
import com.nimba.seedMember
import com.nimba.workflow.WorkflowAction
import com.nimba.workflow.internal.WorkflowService
import org.apache.poi.xwpf.extractor.XWPFWordExtractor
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class FinancingNoticeModuleTest(
    @Autowired private val notices: FinancingNoticeModuleApi,
    @Autowired private val docx: FinancingNoticeDocxExportService,
    @Autowired private val fmps: FmpModuleApi,
    @Autowired private val pvs: PvModuleApi,
    @Autowired private val creditCases: CreditCaseModuleApi,
    @Autowired private val clients: com.nimba.client.ClientModuleApi,
    @Autowired private val analysisSheets: AnalysisSheetModuleApi,
    @Autowired private val guarantees: GuaranteeModuleApi,
    @Autowired private val schedules: AmortizationScheduleRepository,
    @Autowired private val workflow: WorkflowService,
    @Autowired private val users: UserRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
) {
    private fun memberId(
        email: String,
        department: Department,
    ): UUID = requireNotNull(seedMember(users, passwordEncoder, email, department).id)

    /** A dossier with a finalized PV, ready for FMP generation. */
    private fun dossierWithFinalPv(): UUID {
        val dri = memberId("fn-dri-${UUID.randomUUID()}@banque.test", Department.DRI)
        val dcm = memberId("fn-dcm-${UUID.randomUUID()}@banque.test", Department.DCM)
        val drc = memberId("fn-drc-${UUID.randomUUID()}@banque.test", Department.DRC)
        val comite1 = memberId("fn-comite1-${UUID.randomUUID()}@banque.test", Department.COMITE)
        val comite2 = memberId("fn-comite2-${UUID.randomUUID()}@banque.test", Department.COMITE)

        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        com.nimba.seedClient(clients, "Client notification"),
                        ProductType.LEASING,
                        "GNF",
                        dri,
                        contractType = ContractType.AVEC_CONTRAT,
                    ),
                ).id
        val line =
            AmortizationScheduleLine(
                numeroEcheance = "1",
                dateEcheance = LocalDate.of(2026, 5, 1),
                interet = BigDecimal("100.0000"),
                equipement = BigDecimal("900.0000"),
                assurance = BigDecimal.ZERO,
                tracking = BigDecimal.ZERO,
                immatriculation = BigDecimal.ZERO,
                capital = BigDecimal("900.0000"),
                loyerHt = BigDecimal("1000.0000"),
                taxes = BigDecimal.ZERO,
                loyerTtc = BigDecimal("1000.0000"),
                capitalRestantDu = BigDecimal.ZERO,
            )
        schedules.saveAndFlush(AmortizationSchedule(caseId, 1, "echeancier.csv", dri).apply { addLine(line) })
        analysisSheets.create(CreateAnalysisSheetCommand(caseId, dri))
        analysisSheets.publish(caseId)
        creditCases.updateConditionsDeBanque(caseId, UpdateConditionsDeBanqueCommand(tauxInteretPct = BigDecimal("9.5")))
        guarantees.create(CreateGuaranteeCommand(caseId, GuaranteeKind.DETENUE, "Nantissement matériel", dri))
        guarantees.create(CreateGuaranteeCommand(caseId, GuaranteeKind.A_RECUEILLIR, "Caution personnelle de test", dri))

        com.nimba.completeForSubmission(creditCases, guarantees, caseId, dri)
        workflow.act(caseId, dri, WorkflowAction.SUBMIT, null)
        workflow.act(caseId, dcm, WorkflowAction.APPROVE, null)
        workflow.act(caseId, drc, WorkflowAction.APPROVE, null)
        workflow.act(caseId, dcm, WorkflowAction.SEND_TO_COMITE, null)
        workflow.act(caseId, comite1, WorkflowAction.APPROVE, null)
        workflow.act(caseId, comite2, WorkflowAction.APPROVE, null)

        pvs.create(CreatePvCommand(caseId, dcm, LocalDate.of(2026, 7, 13)))
        pvs.finalize(caseId, dcm)
        return caseId
    }

    private fun command(
        caseId: UUID,
        actor: UUID,
        reference: String? = "N°/0001/AFBG/EXCO/DRI/26",
        objet: String? = "l'acquisition de deux (02) engins de test",
        convention: GuaranteeConvention? = GuaranteeConvention.SOUS_SEING_PRIVE,
    ) = SaveFinancingNoticeCommand(
        creditCaseId = caseId,
        actorId = actor,
        reference = reference,
        noticeDate = LocalDate.of(2026, 9, 28),
        destinataireFonction = "Gérant",
        destinataireCivilite = "Monsieur",
        objetFinancement = objet,
        conventionGaranties = convention,
        signataire1 = NoticeSignatory("Signataire Gauche", "Directeur de test", "Monsieur"),
        signataire2 = NoticeSignatory("Signataire Droite", "Directeur Général Adjoint", "Madame"),
    )

    @Test
    fun `generates the notification from the finalized PV and keeps the objet on the dossier`() {
        val caseId = dossierWithFinalPv()
        val dcm = memberId("fn-gen-dcm@banque.test", Department.DCM)

        val notice = notices.create(command(caseId, dcm))

        assertEquals("N°/0001/AFBG/EXCO/DRI/26", notice.reference)
        assertEquals(BigDecimal("900.0000"), notice.articulation.loanAmount)
        assertEquals(BigDecimal("9.500"), notice.conditionsDeBanque.tauxInteretPct)
        val case = creditCases.findById(caseId)!!
        assertEquals("l'acquisition de deux (02) engins de test", case.objetFinancement)
        assertEquals(GuaranteeConvention.SOUS_SEING_PRIVE, case.conventionGaranties)

        val text = XWPFWordExtractor(XWPFDocument(docx.export(caseId).content.inputStream())).text
        assertTrue("N°/0001/AFBG/EXCO/DRI/26" in text, text)
        assertTrue("Conakry, le 28 Septembre 2026" in text, text)
        assertTrue("ATTN : Le Gérant" in text, text)
        assertTrue(
            "crédit-bail de GNF 900 pour l'acquisition de deux (02) engins de test sur une durée de 1 mois." in
                text
                    .replace('\u2019', '\''),
            text,
        )
        assertTrue("Nantissement matériel" in text, text)
        assertTrue("Convention sous seing privé avec :\n-\tCaution personnelle de test." in text, text)
        assertTrue("Frais de mise en place\t: RAS ;" in text, text)
        assertTrue("Taux\t: 9,5%" in text, text)
        assertTrue("SIGNATAIRE GAUCHE" in text && "Directeur Général Adjoint" in text, text)

        // The FMP generated afterwards reads the same objet without retyping it.
        val fmp = fmps.create(CreateFmpCommand(caseId, dcm, "PRET-FN-1", null))
        assertEquals("l'acquisition de deux (02) engins de test", fmp.objetFinancement)
    }

    @Test
    fun `cannot generate the notification before the PV is finalized`() {
        val dri = memberId("fn-early-dri@banque.test", Department.DRI)
        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        com.nimba.seedClient(clients, "Notification trop tôt"),
                        ProductType.LEASING,
                        "GNF",
                        dri,
                        contractType = ContractType.AVEC_CONTRAT,
                    ),
                ).id

        assertFailsWith<ResponseStatusException> { notices.create(command(caseId, dri)) }
    }

    @Test
    fun `a second notification is refused and the first one can be edited`() {
        val caseId = dossierWithFinalPv()
        val dcm = memberId("fn-edit-dcm@banque.test", Department.DCM)
        notices.create(command(caseId, dcm, reference = null, objet = null, convention = null))

        assertFailsWith<ResponseStatusException> { notices.create(command(caseId, dcm)) }

        val updated = notices.update(command(caseId, dcm, reference = "N°/0002/AFBG/EXCO/DRI/26", objet = null))
        assertEquals("N°/0002/AFBG/EXCO/DRI/26", updated.reference)
        assertEquals(GuaranteeConvention.SOUS_SEING_PRIVE, updated.conventionGaranties)
        assertEquals(null, updated.objetFinancement)

        val blank = XWPFWordExtractor(XWPFDocument(docx.export(caseId).content.inputStream())).text
        assertTrue("crédit-bail de GNF 900 sur une durée de 1 mois." in blank, blank)
    }
}
