package com.nimba.financingnotice.internal

import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import com.nimba.financingnotice.FinancingNoticeModuleApi
import org.springframework.stereotype.Component
import java.util.UUID

/** The notification de financement in the dossier ZIP, once generated. */
@Component
class FinancingNoticeDossierPieces(
    private val notices: FinancingNoticeModuleApi,
    private val docx: FinancingNoticeDocxExportService,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> {
        notices.findByCase(creditCaseId)
            ?: return listOf(DossierPiece(65, "Notification de financement", "Non générée", complete = false))
        val export = docx.export(creditCaseId)
        return listOf(
            DossierPiece(
                65,
                "Notification de financement",
                "Générée",
                complete = true,
                files = listOf(DossierFile("05-${export.filename}", export.content)),
            ),
        )
    }
}
