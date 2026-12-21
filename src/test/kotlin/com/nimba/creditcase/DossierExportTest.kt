package com.nimba.creditcase

import com.nimba.TestcontainersConfiguration
import com.nimba.amortizationschedule.internal.AmortizationSchedule
import com.nimba.amortizationschedule.internal.AmortizationScheduleLine
import com.nimba.amortizationschedule.internal.AmortizationScheduleRepository
import com.nimba.amortizationschedule.internal.TradeGenerationService
import com.nimba.analysissheet.AnalysisSheetModuleApi
import com.nimba.analysissheet.CreateAnalysisSheetCommand
import com.nimba.client.ClientModuleApi
import com.nimba.creditcase.internal.DossierExportService
import com.nimba.guarantee.GuaranteeModuleApi
import com.nimba.identity.Department
import com.nimba.identity.internal.UserRepository
import com.nimba.seedClient
import com.nimba.seedMember
import org.apache.poi.xwpf.extractor.XWPFWordExtractor
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.security.crypto.password.PasswordEncoder
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class DossierExportTest(
    @Autowired private val export: DossierExportService,
    @Autowired private val creditCases: CreditCaseModuleApi,
    @Autowired private val clients: ClientModuleApi,
    @Autowired private val analysisSheets: AnalysisSheetModuleApi,
    @Autowired private val schedules: AmortizationScheduleRepository,
    @Autowired private val guarantees: GuaranteeModuleApi,
    @Autowired private val users: UserRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
    @Autowired private val tradeGeneration: TradeGenerationService,
) {
    private fun driMemberId(): UUID {
        val email = "zip-dri-${UUID.randomUUID()}@banque.test"
        return requireNotNull(seedMember(users, passwordEncoder, email, Department.DRI).id)
    }

    @Test
    fun `the ZIP holds the bordereau and each piece, and lists what is missing`() {
        val dri = driMemberId()
        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        seedClient(clients, "Client ZIP"),
                        ProductType.LEASING,
                        "GNF",
                        dri,
                        accountNumber = "0102386501-90",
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
        guarantees.create(
            com.nimba.guarantee.CreateGuaranteeCommand(caseId, com.nimba.guarantee.GuaranteeKind.DETENUE, "Nantissement", dri),
        )

        val zip = export.export(caseId)
        val case = creditCases.getOrThrow(caseId)
        assertEquals("dossier-${case.caseNumber}.zip", zip.filename)

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zip.content)).use { input ->
            generateSequence { input.nextEntry }.forEach { entry -> entries[entry.name] = input.readBytes() }
        }
        assertTrue(entries.keys.any { it.startsWith("00-bordereau-") && it.endsWith(".docx") }, entries.keys.toString())
        assertTrue(entries.keys.any { it.startsWith("01-") && it.endsWith(".docx") }, "FA missing: ${entries.keys}")
        assertTrue(entries.containsKey("02-tableau-amortissement-${case.caseNumber}.csv"), entries.keys.toString())
        assertTrue(entries.containsKey("07-historique-du-dossier.csv"), entries.keys.toString())

        val bordereau =
            XWPFWordExtractor(XWPFDocument(ByteArrayInputStream(entries.getValue("00-bordereau-${case.caseNumber}.docx")))).text
        assertContains(bordereau, case.caseNumber)
        assertContains(bordereau, "Client ZIP")
        assertContains(bordereau, "Leasing avec contrat")
        assertContains(bordereau, "Publiée")
        assertContains(bordereau, "Traités")
        assertContains(bordereau, "Non générés (à compléter)")
        assertContains(bordereau, "Taux d'intérêt manquant (à compléter)")
        assertContains(bordereau, "Garantie 1 (détenue) : Nantissement")
        assertContains(bordereau, "PV du comité de crédit")
        assertContains(bordereau, "Brouillon (0 étape)")
        assertContains(bordereau, "pièces à compléter")
    }

    @Test
    fun `a piece that fails to render does not roll back the whole export`() {
        val dri = driMemberId()
        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        seedClient(clients, "Client Sans Compte"),
                        ProductType.LEASING,
                        "GNF",
                        dri,
                        // No accountNumber: TradeDocxExportService refuses to print a
                        // lettre de change without one (422), which must not poison the
                        // export's own transaction (NIMBA-70, UnexpectedRollbackException).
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
        tradeGeneration.generate(caseId)

        val zip = export.export(caseId)
        val case = creditCases.getOrThrow(caseId)
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zip.content)).use { input ->
            generateSequence { input.nextEntry }.forEach { entry -> entries[entry.name] = input.readBytes() }
        }
        assertTrue(entries.keys.any { it.startsWith("00-bordereau-") && it.endsWith(".docx") }, entries.keys.toString())

        val bordereau =
            XWPFWordExtractor(XWPFDocument(ByteArrayInputStream(entries.getValue("00-bordereau-${case.caseNumber}.docx")))).text
        assertContains(bordereau, "Pièce non générée")
        assertContains(bordereau, "Erreur lors de la génération")
    }
}
