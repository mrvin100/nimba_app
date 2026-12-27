package com.nimba.leasingorder.internal

import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import com.nimba.leasingorder.LeasingOrderKind
import com.nimba.leasingorder.LeasingOrderModuleApi
import org.springframework.stereotype.Component
import java.util.UUID

/** The bon de commande and the bon à livrer in the dossier ZIP, once generated. */
@Component
class LeasingOrderDossierPieces(
    private val orders: LeasingOrderModuleApi,
    private val docx: LeasingOrderDocxExportService,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> =
        LeasingOrderKind.entries.mapIndexed { index, kind ->
            val order = 75 + index
            if (orders.find(creditCaseId, kind) == null) {
                DossierPiece(order, kind.title, "Non généré", complete = false)
            } else {
                val export = docx.export(creditCaseId, kind)
                DossierPiece(
                    order,
                    kind.title,
                    "Généré",
                    complete = true,
                    files = listOf(DossierFile("06-${export.filename}", export.content)),
                )
            }
        }
}
