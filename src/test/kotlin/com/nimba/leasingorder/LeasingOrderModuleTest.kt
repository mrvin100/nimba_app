package com.nimba.leasingorder

import com.nimba.TestcontainersConfiguration
import com.nimba.amortizationschedule.internal.AmortizationSchedule
import com.nimba.amortizationschedule.internal.AmortizationScheduleLine
import com.nimba.amortizationschedule.internal.AmortizationScheduleRepository
import com.nimba.analysissheet.AnalysisSheetModuleApi
import com.nimba.analysissheet.CreateAnalysisSheetCommand
import com.nimba.client.UpdateClientCommand
import com.nimba.creditcase.ContractType
import com.nimba.creditcase.CreateCreditCaseCommand
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.ProductType
import com.nimba.creditcase.UpdateConditionsDeBanqueCommand
import com.nimba.guarantee.CreateGuaranteeCommand
import com.nimba.guarantee.GuaranteeKind
import com.nimba.guarantee.GuaranteeModuleApi
import com.nimba.identity.Department
import com.nimba.identity.internal.UserRepository
import com.nimba.leasingorder.internal.LeasingOrderDocxExportService
import com.nimba.pv.CreatePvCommand
import com.nimba.pv.PvModuleApi
import com.nimba.seedMember
import com.nimba.supplier.SaveSupplierCommand
import com.nimba.supplier.SupplierModuleApi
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
class LeasingOrderModuleTest(
    @Autowired private val orders: LeasingOrderModuleApi,
    @Autowired private val docx: LeasingOrderDocxExportService,
    @Autowired private val supplierApi: SupplierModuleApi,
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
        val dri = memberId("lo-dri-${UUID.randomUUID()}@banque.test", Department.DRI)
        val dcm = memberId("lo-dcm-${UUID.randomUUID()}@banque.test", Department.DCM)
        val drc = memberId("lo-drc-${UUID.randomUUID()}@banque.test", Department.DRC)
        val comite1 = memberId("lo-comite1-${UUID.randomUUID()}@banque.test", Department.COMITE)
        val comite2 = memberId("lo-comite2-${UUID.randomUUID()}@banque.test", Department.COMITE)

        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        com.nimba.seedClient(clients, "Client bons"),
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
        kind: LeasingOrderKind,
        supplierId: UUID? = null,
        numero: String? = null,
    ) = SaveLeasingOrderCommand(
        creditCaseId = caseId,
        actorId = actor,
        kind = kind,
        numeroContratLeasing = numero,
        supplierId = supplierId,
        materiel = "02 véhicules de test",
        dateLivraison = LocalDate.of(2026, 10, 10),
        prixTtc = BigDecimal("1500000"),
        conditionsReglement = "40% à la livraison\n60% à trois mois",
        documentDate = LocalDate.of(2026, 9, 28),
        signataire1 = OrderSignatory("Signataire Gauche", "Responsable Leasing", "Monsieur"),
        signataire2 = OrderSignatory("Signataire Droite", "Directeur Général Adjoint", "Monsieur"),
    )

    private fun text(
        caseId: UUID,
        kind: LeasingOrderKind,
    ): String = XWPFWordExtractor(XWPFDocument(docx.export(caseId, kind).content.inputStream())).text.replace('\u2019', '\'')

    @Test
    fun `the supplier and the contract number are entered once and printed by both bons`() {
        val caseId = dossierWithFinalPv()
        val dcm = memberId("lo-gen-dcm@banque.test", Department.DCM)
        val case = creditCases.findById(caseId)!!
        clients.update(
            case.clientId,
            UpdateClientCommand(
                raisonSociale = "Client bons",
                formeJuridique = "SARL",
                capitalSocial = "GNF 1 000 000",
                adressePhysique = "Conakry",
                rccm = "RCCM-TEST-1",
                principalDirigeant = "Dirigeant Test",
                fonctionDirigeant = "Gérant statutaire",
            ),
        )
        val supplier =
            supplierApi.create(
                SaveSupplierCommand(
                    raisonSociale = "Fournisseur Test",
                    formeJuridique = "SARL",
                    capitalSocial = "GNF 500 000",
                    siegeSocial = "Kaloum",
                    rccm = "RCCM-FOUR-1",
                    representantNom = "Représentant Test",
                    representantFonction = "Gérant",
                ),
            )

        val bc = orders.save(command(caseId, dcm, LeasingOrderKind.BON_COMMANDE, supplier.id, "0000001"))
        assertEquals("0000001", bc.numeroContratLeasing)
        assertEquals("Fournisseur Test", bc.supplier?.raisonSociale)
        val dossier = creditCases.findById(caseId)!!
        assertEquals(supplier.id, dossier.supplierId)
        assertEquals("0000001", dossier.numeroContratLeasing)

        // The bon à livrer reads both from the dossier without retyping them.
        val bal = orders.save(command(caseId, dcm, LeasingOrderKind.BON_A_LIVRER))
        assertEquals("0000001", bal.numeroContratLeasing)
        assertEquals(null, bal.conditionsReglement)

        val bcText = text(caseId, LeasingOrderKind.BON_COMMANDE)
        assertTrue("Réf : CONTRAT DE LEASING N° 0000001" in bcText, bcText)
        assertTrue("représentée respectivement par M. Signataire Gauche, Responsable Leasing" in bcText, bcText)
        assertTrue(
            "La société « Client bons » SARL au capital de GNF 1 000 000 dont le siège est situé à Conakry, immatriculée au " +
                "Registre du Commerce et du Crédit Mobilier sous le numéro RCCM-TEST-1, représentée aux présentes par son " +
                "Gérant statutaire, Dirigeant Test" in bcText,
            bcText,
        )
        assertTrue("La société « Fournisseur Test » SARL au capital de GNF 500 000" in bcText, bcText)
        assertTrue("1 500 000 GNF" in bcText && "10/10/2026" in bcText, bcText)
        assertTrue("POUR COMPTE DE LA SOCIETE CLIENT BONS" in bcText, bcText)
        assertTrue("Condition de règlement : 40% à la livraison" in bcText, bcText)
        assertTrue("CONDITIONS D'ACHAT" in bcText && "Article 9" in bcText, bcText)

        val balText = text(caseId, LeasingOrderKind.BON_A_LIVRER)
        assertTrue("BON A LIVRER" in balText && "CONTRAT DE LEASING N° 0000001" in balText, balText)
        assertTrue("Nous vous autorisons expressément" in balText, balText)
        assertTrue("SIGNATAIRE DROITE" in balText, balText)
    }

    @Test
    fun `cannot generate a bon before the PV is finalized`() {
        val dri = memberId("lo-early-dri@banque.test", Department.DRI)
        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        com.nimba.seedClient(clients, "Bons trop tôt"),
                        ProductType.LEASING,
                        "GNF",
                        dri,
                        contractType = ContractType.AVEC_CONTRAT,
                    ),
                ).id

        assertFailsWith<ResponseStatusException> { orders.save(command(caseId, dri, LeasingOrderKind.BON_COMMANDE)) }
    }

    @Test
    fun `an unknown supplier is refused`() {
        val caseId = dossierWithFinalPv()
        val dcm = memberId("lo-unknown-dcm@banque.test", Department.DCM)

        assertFailsWith<ResponseStatusException> {
            orders.save(command(caseId, dcm, LeasingOrderKind.BON_COMMANDE, supplierId = UUID.randomUUID()))
        }
    }
}
