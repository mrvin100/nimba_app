package com.nimba.guarantee.internal

import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import com.nimba.guarantee.GuaranteeKind
import com.nimba.guarantee.GuaranteeModuleApi
import org.springframework.stereotype.Component
import java.util.UUID

/** One bordereau line per guarantee, with its proof files under garanties/ in the ZIP. */
@Component
class GuaranteeDossierPieces(
    private val guarantees: GuaranteeModuleApi,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> {
        val all = guarantees.listByCase(creditCaseId)
        if (all.isEmpty()) return listOf(DossierPiece(50, "Garanties", "Aucune garantie", complete = false))
        return all.mapIndexed { index, guarantee ->
            val number = index + 1
            val files =
                guarantee.attachments.map { attachment ->
                    val file = guarantees.readAttachment(guarantee.id, attachment.id)
                    DossierFile("04-garanties/garantie-$number-${safe(file.fileName)}", file.bytes)
                }
            val kind =
                when (guarantee.kind) {
                    GuaranteeKind.DETENUE -> "détenue"
                    GuaranteeKind.A_RECUEILLIR -> "à recueillir"
                }
            DossierPiece(
                order = 50 + number,
                label = "Garantie $number ($kind) : ${guarantee.description}",
                status =
                    when (files.size) {
                        0 -> "Sans pièce jointe"
                        1 -> "1 pièce jointe"
                        else -> "${files.size} pièces jointes"
                    },
                complete = true,
                files = files,
            )
        }
    }

    /** Keeps an uploaded file name safe as a ZIP path (no folders, no control characters). */
    private fun safe(name: String): String = name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").ifBlank { "piece" }
}
