package com.nimba.pv.internal

import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import com.nimba.pv.PvModuleApi
import com.nimba.pv.PvStatus
import org.springframework.stereotype.Component
import java.util.UUID

/** The comité's PV in the dossier ZIP, once finalized (a draft has no document yet). */
@Component
class PvDossierPieces(
    private val pvs: PvModuleApi,
    private val docx: PvDocxExportService,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> {
        val pv = pvs.findByCase(creditCaseId) ?: return listOf(DossierPiece(60, "PV du comité de crédit", "Non généré", complete = false))
        if (pv.status != PvStatus.FINAL) return listOf(DossierPiece(60, "PV du comité de crédit", "Brouillon", complete = false))
        val export = docx.export(creditCaseId)
        return listOf(
            DossierPiece(
                60,
                "PV du comité de crédit",
                "Finalisé",
                complete = true,
                files = listOf(DossierFile("05-${export.filename}", export.content)),
            ),
        )
    }
}
