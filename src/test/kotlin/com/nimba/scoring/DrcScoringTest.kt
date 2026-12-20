package com.nimba.scoring

import com.nimba.TestcontainersConfiguration
import com.nimba.amortizationschedule.internal.AmortizationSchedule
import com.nimba.amortizationschedule.internal.AmortizationScheduleLine
import com.nimba.amortizationschedule.internal.AmortizationScheduleRepository
import com.nimba.analysissheet.AnalysisSheetModuleApi
import com.nimba.analysissheet.CreateAnalysisSheetCommand
import com.nimba.analysissheet.FaPilier
import com.nimba.client.ClientModuleApi
import com.nimba.completeForSubmission
import com.nimba.creditcase.ContractType
import com.nimba.creditcase.CreateCreditCaseCommand
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.ProductType
import com.nimba.guarantee.GuaranteeModuleApi
import com.nimba.identity.Department
import com.nimba.identity.internal.UserRepository
import com.nimba.scoring.internal.DrcScoringService
import com.nimba.seedClient
import com.nimba.seedMember
import com.nimba.workflow.WorkflowAction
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
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class DrcScoringTest(
    @Autowired private val scoring: DrcScoringService,
    @Autowired private val workflow: WorkflowService,
    @Autowired private val creditCases: CreditCaseModuleApi,
    @Autowired private val clients: ClientModuleApi,
    @Autowired private val analysisSheets: AnalysisSheetModuleApi,
    @Autowired private val schedules: AmortizationScheduleRepository,
    @Autowired private val guarantees: GuaranteeModuleApi,
    @Autowired private val users: UserRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
) {
    private fun memberId(department: Department): UUID {
        val email = "score-${department.name.lowercase()}-${UUID.randomUUID()}@banque.test"
        return requireNotNull(seedMember(users, passwordEncoder, email, department).id)
    }

    private val allFours = FaPilier.entries.filter { it in DrcScoringService.WEIGHTS }.associateWith { 4 to null as String? }

    /** A dossier submitted and approved by the DCM: it waits on the DRC analysis. */
    private fun dossierAtDrc(dri: UUID): UUID {
        val caseId =
            creditCases
                .createCase(
                    CreateCreditCaseCommand(
                        seedClient(clients, "Client notation"),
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
        completeForSubmission(creditCases, guarantees, caseId, dri)
        workflow.act(caseId, dri, WorkflowAction.SUBMIT, null)
        workflow.act(caseId, memberId(Department.DCM), WorkflowAction.APPROVE, null)
        return caseId
    }

    @Test
    fun `the DRC scores each pillar, the final score is the equal-weight mean, and each scoring is a version`() {
        val caseId = dossierAtDrc(memberId(Department.DRI))
        val drc = memberId(Department.DRC)
        assertTrue(scoring.canScore(caseId, drc))

        val first =
            scoring.score(
                caseId,
                drc,
                mapOf(
                    FaPilier.PILIER_1 to (4 to "Entreprise connue"),
                    FaPilier.PILIER_2 to (3 to null),
                    FaPilier.PILIER_3 to (5 to null),
                    FaPilier.PILIER_4 to (3 to "Sûretés à renforcer"),
                ),
                "Avis favorable sous réserve",
            )
        assertEquals(1, first.versionNumber)
        assertEquals(BigDecimal("3.75"), first.finalScore)

        val second = scoring.score(caseId, drc, allFours, null)
        assertEquals(2, second.versionNumber)
        assertEquals(BigDecimal("4.00"), second.finalScore)

        val versions = scoring.list(caseId)
        assertEquals(listOf(2, 1), versions.map { it.versionNumber })
        assertEquals("Avis favorable sous réserve", versions.last().observation)
        assertEquals(
            "Sûretés à renforcer",
            versions
                .last()
                .lines
                .first { it.pilier == FaPilier.PILIER_4 }
                .comment,
        )
    }

    @Test
    fun `only the DRC scores, only during its analysis, and every pillar must be scored from 1 to 5`() {
        val dri = memberId(Department.DRI)
        val caseId = dossierAtDrc(dri)
        val drc = memberId(Department.DRC)

        val notDrc = assertFailsWith<ResponseStatusException> { scoring.score(caseId, memberId(Department.DCM), allFours, null) }
        assertEquals(HttpStatus.FORBIDDEN, notDrc.statusCode)
        assertFalse(scoring.canScore(caseId, dri))

        val missing =
            assertFailsWith<ResponseStatusException> {
                scoring.score(caseId, drc, allFours - FaPilier.PILIER_2, null)
            }
        assertEquals(HttpStatus.BAD_REQUEST, missing.statusCode)
        val outOfRange =
            assertFailsWith<ResponseStatusException> {
                scoring.score(caseId, drc, allFours + (FaPilier.PILIER_1 to (6 to null)), null)
            }
        assertEquals(HttpStatus.BAD_REQUEST, outOfRange.statusCode)

        workflow.act(caseId, drc, WorkflowAction.APPROVE, null)
        val afterAnalysis = assertFailsWith<ResponseStatusException> { scoring.score(caseId, drc, allFours, null) }
        assertEquals(HttpStatus.CONFLICT, afterAnalysis.statusCode)
        assertFalse(scoring.canScore(caseId, drc))
    }
}
