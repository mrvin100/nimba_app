package com.nimba.fmp.internal

import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import com.nimba.fmp.FmpModuleApi
import org.springframework.stereotype.Component
import java.util.UUID

/** The fiche de mise en place in the dossier ZIP, once generated. */
@Component
class FmpDossierPieces(
    private val fmps: FmpModuleApi,
    private val docx: FmpDocxExportService,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> {
        val fmp =
            fmps.findByCase(creditCaseId) ?: return listOf(DossierPiece(70, "Fiche de mise en place", "Non générée", complete = false))
        val export = docx.export(creditCaseId)
        return listOf(
            DossierPiece(
                70,
                "Fiche de mise en place",
                "Générée (prêt ${fmp.numeroPret})",
                complete = true,
                files = listOf(DossierFile("06-${export.filename}", export.content)),
            ),
        )
    }
}
