package com.nimba.scoring.internal

import com.nimba.analysissheet.FaPilier
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.getOrThrow
import com.nimba.identity.Department
import com.nimba.identity.IdentityModuleApi
import com.nimba.workflow.WorkflowModuleApi
import com.nimba.workflow.WorkflowStatus
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

/**
 * The DRC's scoring of a dossier (lot 9): a mark from 1 to 5 for each of the
 * three pillars of the fiche d'analyse, weighted into a final score out of 5.
 * Only the DRC scores, and only while the dossier is in its analysis; each
 * scoring is kept as a new version. The weights are equal for now, and stored
 * on each line so a later change never rewrites an earlier scoring.
 */
@Service
class DrcScoringService(
    private val scores: DrcScoreRepository,
    private val creditCases: CreditCaseModuleApi,
    private val workflow: WorkflowModuleApi,
    private val identity: IdentityModuleApi,
) {
    companion object {
        /**
         * The scored phases with their weight in percent: equal weights
         * (Vincent's choice of 19/12/2026), over the three piliers of the bank's
         * December 2026 models — 34/33/33 since a weight is a whole percent.
         */
        val WEIGHTS: Map<FaPilier, Int> =
            linkedMapOf(
                FaPilier.PILIER_1 to 34,
                FaPilier.PILIER_2 to 33,
                FaPilier.PILIER_3 to 33,
            )

        val LABELS: Map<FaPilier, String> =
            mapOf(
                FaPilier.PILIER_1 to "Pilier 1 : connaissance de l'entreprise",
                FaPilier.PILIER_2 to "Pilier 2 : projet, contrat ou marché à financer",
                FaPilier.PILIER_3 to "Pilier 3 : analyse des risques",
            )
    }

    @Transactional(readOnly = true)
    fun list(creditCaseId: UUID): List<DrcScore> {
        creditCases.getOrThrow(creditCaseId)
        return scores.findByCreditCaseIdOrderByVersionNumberDesc(creditCaseId)
    }

    /** Whether [callerId] may score the dossier right now: a DRC member, during the DRC analysis. */
    @Transactional(readOnly = true)
    fun canScore(
        creditCaseId: UUID,
        callerId: UUID,
    ): Boolean =
        Department.DRC in identity.departmentsOf(callerId) &&
            workflow.statusOf(creditCaseId) == WorkflowStatus.EN_REVUE_DRC

    @Transactional
    fun score(
        creditCaseId: UUID,
        callerId: UUID,
        marks: Map<FaPilier, Pair<Int, String?>>,
        observation: String?,
    ): DrcScore {
        creditCases.getOrThrow(creditCaseId)
        if (Department.DRC !in identity.departmentsOf(callerId)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Seule la DRC note les dossiers")
        }
        if (workflow.statusOf(creditCaseId) != WorkflowStatus.EN_REVUE_DRC) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "La notation se fait pendant l'analyse DRC du dossier")
        }
        if (marks.keys != WEIGHTS.keys) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Notez chacun des quatre piliers de la fiche d'analyse")
        }
        if (marks.values.any { (mark, _) -> mark !in 1..5 }) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Chaque note va de 1 à 5")
        }

        val lines =
            WEIGHTS.map { (pilier, weight) ->
                val (mark, comment) = marks.getValue(pilier)
                DrcScoreLine(pilier, weight, mark, comment?.trim()?.takeIf { it.isNotEmpty() })
            }
        val version = (scores.findByCreditCaseIdOrderByVersionNumberDesc(creditCaseId).firstOrNull()?.versionNumber ?: 0) + 1
        return scores.saveAndFlush(
            DrcScore(
                creditCaseId = creditCaseId,
                versionNumber = version,
                scoredBy = callerId,
                finalScore = finalScore(lines),
                observation = observation?.trim()?.takeIf { it.isNotEmpty() },
                lines = lines.toMutableList(),
            ),
        )
    }

    /** The weighted mean of the marks, out of 5, to two decimals. */
    fun finalScore(lines: List<DrcScoreLine>): BigDecimal {
        val totalWeight = lines.sumOf { it.weightPct }
        val weighted = lines.sumOf { it.mark * it.weightPct }
        return BigDecimal(weighted).divide(BigDecimal(totalWeight), 2, RoundingMode.HALF_UP)
    }
}
