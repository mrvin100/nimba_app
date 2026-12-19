package com.nimba.scoring.internal

import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import org.springframework.stereotype.Component
import java.util.UUID

/** The DRC's latest score on the dossier bordereau. */
@Component
class DrcScoreDossierPieces(
    private val scores: DrcScoreRepository,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> {
        val latest = scores.findByCreditCaseIdOrderByVersionNumberDesc(creditCaseId).firstOrNull()
        return listOf(
            if (latest == null) {
                DossierPiece(25, "Notation DRC", "Non notée", complete = false)
            } else {
                val score = latest.finalScore.toPlainString().replace('.', ',')
                DossierPiece(25, "Notation DRC", "$score / 5 (version ${latest.versionNumber})", complete = true)
            },
        )
    }
}
