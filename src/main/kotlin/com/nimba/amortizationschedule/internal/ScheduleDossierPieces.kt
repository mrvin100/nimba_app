package com.nimba.amortizationschedule.internal

import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import com.nimba.creditcase.getOrThrow
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.util.UUID

/**
 * The TA and the traités in the dossier ZIP. The TA is the file the DRI
 * imported, as it was uploaded; when that original is no longer on disk, its
 * lines are written out as a CSV instead.
 */
@Component
class ScheduleDossierPieces(
    private val creditCases: CreditCaseModuleApi,
    private val schedules: AmortizationScheduleRepository,
    private val trades: TradeRepository,
    private val storage: ScheduleFileStorage,
    private val tradeDocx: TradeDocxExportService,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> {
        val case = creditCases.getOrThrow(creditCaseId)
        val schedule = schedules.findFirstByCreditCaseIdOrderByVersionNumberDesc(creditCaseId)
        val taPiece =
            if (schedule == null) {
                DossierPiece(30, "Tableau d'amortissement", "Non importé", complete = false)
            } else {
                val original = storage.read(creditCaseId, schedule.versionNumber)
                val file =
                    if (original != null) {
                        DossierFile("02-tableau-amortissement-${case.caseNumber}.${original.first}", original.second)
                    } else {
                        DossierFile("02-tableau-amortissement-${case.caseNumber}.csv", linesCsv(schedule))
                    }
                DossierPiece(
                    30,
                    "Tableau d'amortissement",
                    "Importé (version ${schedule.versionNumber}, ${schedule.lines.size} échéances, fichier ${schedule.originalFilename})",
                    complete = true,
                    files = listOf(file),
                )
            }

        val activeTrades = trades.findByCreditCaseIdAndActiveIsTrueOrderByDueDateAsc(creditCaseId)
        val tradesPiece =
            if (activeTrades.isEmpty()) {
                DossierPiece(40, "Traités", "Non générés", complete = false)
            } else {
                val export = tradeDocx.export(creditCaseId)
                DossierPiece(
                    40,
                    "Traités",
                    "${activeTrades.size} traité${if (activeTrades.size > 1) "s" else ""} généré${if (activeTrades.size > 1) "s" else ""}",
                    complete = true,
                    files = listOf(DossierFile("03-${export.filename}", export.content)),
                )
            }
        return listOf(taPiece, tradesPiece)
    }

    private fun linesCsv(schedule: AmortizationSchedule): ByteArray {
        val header =
            "N° échéance;Date;Intérêt;Équipement;Assurance;Tracking;Immatriculation;Capital;Loyer HT;Taxes;Loyer TTC;Capital restant dû"
        val rows =
            schedule.lines.map { line ->
                listOf(
                    line.numeroEcheance,
                    line.dateEcheance?.toString() ?: "",
                    line.interet.csv(),
                    line.equipement.csv(),
                    line.assurance.csv(),
                    line.tracking.csv(),
                    line.immatriculation.csv(),
                    line.capital.csv(),
                    line.loyerHt.csv(),
                    line.taxes.csv(),
                    line.loyerTtc.csv(),
                    line.capitalRestantDu?.csv() ?: "",
                ).joinToString(";")
            }
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        return bom + (listOf(header) + rows).joinToString("\r\n").toByteArray(Charsets.UTF_8)
    }

    private fun BigDecimal.csv(): String = stripTrailingZeros().toPlainString().replace('.', ',')
}
