package com.nimba.followup.internal

import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import org.springframework.stereotype.Component
import java.util.UUID

/** One bordereau line per signed piece, with its scan under 08-pieces-signees/ in the ZIP. */
@Component
class FollowUpDossierPieces(
    private val followUp: FollowUpService,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> =
        followUp.piecesOf(creditCaseId).mapIndexed { index, piece ->
            val number = index + 1
            val key = piece.storageKey
            DossierPiece(
                order = 80 + number,
                label = "Pièce signée $number : ${piece.label}",
                status = if (key != null) "Reçue" else "Non reçue",
                complete = key != null,
                files =
                    if (key != null) {
                        listOf(DossierFile("08-pieces-signees/piece-$number-${safe(piece.fileName ?: "scan")}", followUp.load(key)))
                    } else {
                        emptyList()
                    },
            )
        }

    /** Keeps an uploaded file name safe as a ZIP path (no folders, no control characters). */
    private fun safe(name: String): String = name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").ifBlank { "scan" }
}
