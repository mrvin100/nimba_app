package com.nimba.analysissheet

import com.nimba.TestcontainersConfiguration
import com.nimba.amortizationschedule.internal.AmortizationSchedule
import com.nimba.amortizationschedule.internal.AmortizationScheduleLine
import com.nimba.amortizationschedule.internal.AmortizationScheduleRepository
import com.nimba.analysissheet.internal.AnalysisSheetDocxExportService
import com.nimba.creditcase.ContractType
import com.nimba.creditcase.CreateCreditCaseCommand
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.ProductType
import com.nimba.identity.Department
import com.nimba.identity.internal.User
import com.nimba.identity.internal.UserRepository
import com.nimba.workflow.WorkflowAction
import com.nimba.workflow.WorkflowStatus
import com.nimba.workflow.internal.WorkflowEvent
import com.nimba.workflow.internal.WorkflowEventRepository
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class AnalysisSheetDocxExportTest(
    @Autowired private val creditCases: CreditCaseModuleApi,
    @Autowired private val clients: com.nimba.client.ClientModuleApi,
    @Autowired private val schedules: AmortizationScheduleRepository,
    @Autowired private val sheets: AnalysisSheetModuleApi,
    @Autowired private val export: AnalysisSheetDocxExportService,
    @Autowired private val workflowEvents: WorkflowEventRepository,
    @Autowired private val users: UserRepository,
) {
    private fun analystId(): UUID =
        requireNotNull(
            users
                .saveAndFlush(
                    User(fullName = "Analyste FA", email = "fa-${UUID.randomUUID()}@banque.test", passwordHash = "hash"),
                ).id,
        )

    private fun preparedCaseId(analyst: UUID): UUID {
        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        com.nimba.seedClient(clients, "SOCIETE TEST"),
                        ProductType.LEASING,
                        "GNF",
                        analyst,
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
        schedules.saveAndFlush(
            AmortizationSchedule(
                creditCaseId = caseId,
                versionNumber = 1,
                originalFilename = "echeancier.csv",
                uploadedBy = UUID.randomUUID(),
            ).apply { addLine(line) },
        )
        return caseId
    }

    private fun allText(bytes: ByteArray): String =
        XWPFDocument(ByteArrayInputStream(bytes)).use { doc ->
            buildString {
                doc.paragraphs.forEach { appendLine(it.text) }
                doc.tables.forEach { table ->
                    table.rows.forEach { row -> row.tableCells.forEach { appendLine(it.text) } }
                }
            }
        }

    @Test
    fun `exports the bank models' structure with cover, three piliers, conclusion and the écheancier`() {
        val analyst = analystId()
        val caseId = preparedCaseId(analyst)
        sheets.create(CreateAnalysisSheetCommand(caseId, analyst))
        sheets.updateSection(caseId, FaSectionKey.PILIER1_SYNTHESE, "Relation jugée favorable.")
        sheets.updateSection(
            caseId,
            FaSectionKey.PILIER1_SIGNATAIRES,
            """{"rows":[{"nom":"DIALLO A.","piece":"R0423513","validite":"16/10/2026"}]}""",
        )
        sheets.updateSection(
            caseId,
            FaSectionKey.PILIER1_RELATIONS_BANCAIRES,
            """{"rows":[{"banque":"BANQUE CONFRERE","mouvementExercice":"RAS","mouvementsEnCours":"125 000 USD"}]}""",
        )
        sheets.updateSection(
            caseId,
            FaSectionKey.PILIER2_CONTRAT,
            """{"maitreOuvrage":"TOTAL ENERGIES","domiciliation":"AFRILAND FIRST BANK"}""",
        )
        sheets.updateSection(caseId, FaSectionKey.CONCLUSION_FOURNISSEUR, "Concessionnaire test, distributeur de la marque.")

        val result = export.export(caseId)
        val text = allText(result.content)

        assertTrue(result.filename.startsWith("fiche-analyse-"))
        // Title and cover.
        assertContains(text, "FICHE D’ANALYSE LEASING")
        assertContains(text, "INFORMATIONS SUR LA DEMANDE")
        assertContains(text, "INFORMATIONS INTERNES")
        assertContains(text, "PROPOSITION DE DECISION")
        assertContains(text, "CONDITIONS DE GARANTIE")
        // Three piliers in document order with the models' headings.
        val pilier1 = text.indexOf("PILIER 1 : CONNAISSANCE DE L’ENTREPRISE")
        val pilier2 = text.indexOf("PILIER 2 : ANALYSE DU PROJET/CONTRAT/MARCHE A FINANCER")
        val pilier3 = text.indexOf("PILIER 3 : ANALYSE DES RISQUES")
        assertTrue(pilier1 in 0 until pilier2 && pilier2 < pilier3, "piliers out of order")
        assertFalse(text.contains("PILIER 4"))
        assertContains(text, "1.13.1.5 ENGAGEMENTS EXTRA-BANCAIRES")
        assertContains(text, "SYNTHÈSE DES RATIOS")
        assertContains(text, "2.7 JUSTIFICATIFS DES BESOINS EXPRIMÉS")
        assertContains(text, "V – CONCLUSION")
        assertContains(text, "PRESENTATION DU FOURNISSEUR")
        // Saved section content lands in the document; 1.8 is printed one column per bank.
        assertContains(text, "Relation jugée favorable.")
        assertContains(text, "R0423513")
        assertContains(text, "BANQUE CONFRERE")
        assertContains(text, "Mouvements exercice en cours")
        assertContains(text, "AFRILAND FIRST BANK")
        assertContains(text, "Concessionnaire test")
        // Defaults print even though never edited.
        assertContains(text, "La maîtrise du cash")
        assertContains(text, "La signature du contrat de cession")
        // 2.10 reprints the imported échéancier rows.
        assertContains(text, "01/05/2026")
        // The optional payer sections of a dossier without contract never show here.
        assertFalse(text.contains("ANNEXE"))
        // Typography follows the template.
        val doc = XWPFDocument(ByteArrayInputStream(result.content))
        val fonts =
            doc.paragraphs
                .flatMap { it.runs }
                .mapNotNull { it.fontFamily }
                .toSet()
        assertEquals(setOf("Tahoma"), fonts)
        doc.close()
    }

    @Test
    fun `computes the ratio synthesis from the captured bilan and compte de résultat`() {
        val analyst = analystId()
        val caseId = preparedCaseId(analyst)
        sheets.create(CreateAnalysisSheetCommand(caseId, analyst))
        // Made-up statements.
        sheets.updateSection(
            caseId,
            FaSectionKey.PILIER1_BILAN,
            """{"years":["2026"],"lines":[
              {"label":"Total Actif immobilisé","values":["6 100 000"]},
              {"label":"Total Actif circulant","values":["2 900 000"]},
              {"label":"Total Trésorerie-Actif","values":["1 000 000"]},
              {"label":"TOTAL GENERAL ACTIF","values":["10 000 000"]},
              {"label":"Total Capitaux propres","values":["2 000 000"]},
              {"label":"Total Passif circulant","values":["8 000 000"]}
            ]}""",
        )
        sheets.updateSection(
            caseId,
            FaSectionKey.PILIER1_COMPTE_RESULTAT,
            """{"years":["2026"],"lines":[{"label":"Résultat net","values":["2 200 000"]}]}""",
        )
        sheets.updateSection(caseId, FaSectionKey.PILIER1_RATIOS, """{"observations":{"LIQUIDITE_GENERALE":"États provisoires."}}""")

        val text = allText(export.export(caseId).content)

        assertContains(text, "Supérieur à 50 %")
        assertContains(text, "61 %") // immobilisation
        assertContains(text, "22 %") // rendement des actifs
        assertContains(text, "49 %") // liquidité générale
        assertContains(text, "400 %") // endettement: every debt over the equity
        assertContains(text, "États provisoires.")
    }

    @Test
    fun `prints the DCM and comité observations with the analyst's answers`() {
        val analyst = analystId()
        val caseId = preparedCaseId(analyst)
        sheets.create(CreateAnalysisSheetCommand(caseId, analyst))
        val dcm =
            workflowEvents.saveAndFlush(
                WorkflowEvent(
                    creditCaseId = caseId,
                    actorId = analyst,
                    actorDepartment = Department.DCM,
                    action = WorkflowAction.REQUEST_CHANGES,
                    fromStatus = WorkflowStatus.EN_REVUE_DCM,
                    toStatus = WorkflowStatus.BROUILLON,
                    comment = "Fournir le dossier d'ouverture\nQuitus fiscal",
                ),
            )
        workflowEvents.saveAndFlush(
            WorkflowEvent(
                creditCaseId = caseId,
                actorId = analyst,
                actorDepartment = Department.COMITE,
                action = WorkflowAction.REQUEST_COMPLETION,
                fromStatus = WorkflowStatus.PRET_POUR_COMITE,
                toStatus = WorkflowStatus.A_COMPLETER,
                comment = "Titre foncier",
            ),
        )
        sheets.updateSection(
            caseId,
            FaSectionKey.OBSERVATIONS_REPONSES,
            """{"reponses":{"${dcm.id}:1":"Nous avons obtenu un quitus fiscal à jour"}}""",
        )

        val text = allText(export.export(caseId).content)

        assertContains(text, "OBSERVATIONS DE LA DCM")
        assertContains(text, "A. Fournir le dossier d’ouverture")
        assertContains(text, "B. Quitus fiscal")
        assertContains(text, "Nous avons obtenu un quitus fiscal à jour")
        assertContains(text, "OBSERVATIONS DU COMITE DE CREDIT")
        assertContains(text, "A. Titre foncier")
        assertContains(text, "En cours")
    }

    @Test
    fun `exports the full skeleton with RAS even when the FA was never initiated`() {
        val analyst = analystId()
        val caseId = preparedCaseId(analyst)

        val text = allText(export.export(caseId).content)

        assertContains(text, "PILIER 1 : CONNAISSANCE DE L’ENTREPRISE")
        assertContains(text, "SYNTHÈSE SUR LA CONNAISSANCE DE LA RELATION")
        assertContains(text, "RAS")
    }
}
