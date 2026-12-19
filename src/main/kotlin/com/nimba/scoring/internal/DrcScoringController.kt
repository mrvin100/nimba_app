package com.nimba.scoring.internal

import com.nimba.analysissheet.FaPilier
import com.nimba.identity.IdentityModuleApi
import com.nimba.shared.CurrentUser
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class DrcScoreMarkRequest(
    @field:NotNull
    val pilier: FaPilier,
    @field:Min(1, message = "Chaque note va de 1 à 5")
    @field:Max(5, message = "Chaque note va de 1 à 5")
    val mark: Int,
    @field:Size(max = 2000, message = "2 000 caractères maximum")
    val comment: String? = null,
)

data class DrcScoreRequest(
    @field:Valid
    val marks: List<DrcScoreMarkRequest>,
    @field:Size(max = 5000, message = "5 000 caractères maximum")
    val observation: String? = null,
)

data class DrcPillarResponse(
    val pilier: FaPilier,
    val label: String,
    val weightPct: Int,
)

data class DrcScoreLineResponse(
    val pilier: FaPilier,
    val label: String,
    val weightPct: Int,
    val mark: Int,
    val comment: String?,
)

data class DrcScoreResponse(
    val version: Int,
    val scoredBy: String,
    val scoredAt: Instant,
    val finalScore: BigDecimal,
    val observation: String?,
    val lines: List<DrcScoreLineResponse>,
)

/** The dossier's scorings, newest first, with the scored pillars and whether the caller may score now. */
data class DrcScoringResponse(
    val pillars: List<DrcPillarResponse>,
    val canScore: Boolean,
    val versions: List<DrcScoreResponse>,
)

@RestController
@RequestMapping("/credit-cases/{caseId}/drc-scores")
class DrcScoringController(
    private val scoring: DrcScoringService,
    private val identity: IdentityModuleApi,
    private val currentUser: CurrentUser,
) {
    @GetMapping
    fun get(
        @PathVariable caseId: UUID,
    ): DrcScoringResponse =
        DrcScoringResponse(
            pillars = DrcScoringService.WEIGHTS.map { (pilier, weight) -> DrcPillarResponse(pilier, label(pilier), weight) },
            canScore = scoring.canScore(caseId, currentUser.id()),
            versions = scoring.list(caseId).map { it.toResponse() },
        )

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun score(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: DrcScoreRequest,
    ): DrcScoreResponse =
        scoring
            .score(
                caseId,
                currentUser.id(),
                request.marks.associate { it.pilier to (it.mark to it.comment) },
                request.observation,
            ).toResponse()

    private fun DrcScore.toResponse(): DrcScoreResponse =
        DrcScoreResponse(
            version = versionNumber,
            scoredBy = identity.findUser(scoredBy)?.fullName ?: "—",
            scoredAt = scoredAt,
            finalScore = finalScore,
            observation = observation,
            lines =
                lines
                    .sortedBy { it.pilier.ordinal }
                    .map { DrcScoreLineResponse(it.pilier, label(it.pilier), it.weightPct, it.mark, it.comment) },
        )

    private fun label(pilier: FaPilier): String = DrcScoringService.LABELS[pilier] ?: pilier.name
}
