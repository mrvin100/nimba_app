package com.nimba.analysissheet.internal

import com.nimba.analysissheet.AnalysisSheetModuleApi
import com.nimba.analysissheet.AnalysisSheetStatus
import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import org.springframework.stereotype.Component
import java.util.UUID

/** The fiche d'analyse in the dossier ZIP, as its Word export prints it. */
@Component
class AnalysisSheetDossierPieces(
    private val analysisSheets: AnalysisSheetModuleApi,
    private val docx: AnalysisSheetDocxExportService,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> {
        val sheet =
            analysisSheets.findByCase(creditCaseId)
                ?: return listOf(DossierPiece(20, "Fiche d'analyse", "Non initiée", complete = false))
        val export = docx.export(creditCaseId)
        val published = sheet.status == AnalysisSheetStatus.PUBLISHED
        return listOf(
            DossierPiece(
                20,
                "Fiche d'analyse",
                if (published) "Publiée" else "Brouillon",
                complete = published,
                files = listOf(DossierFile("01-${export.filename}", export.content)),
            ),
        )
    }
}
