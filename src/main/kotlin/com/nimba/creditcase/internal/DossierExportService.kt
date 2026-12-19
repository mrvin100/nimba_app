package com.nimba.creditcase.internal

import com.nimba.creditcase.ContractType
import com.nimba.creditcase.CreditCaseInfo
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import com.nimba.creditcase.ProductType
import com.nimba.creditcase.getOrThrow
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.apache.poi.xwpf.usermodel.XWPFTableCell
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The dossier ZIP, ready to stream back as a download. */
class DossierExport(
    val filename: String,
    val content: ByteArray,
)

/**
 * Builds the constituted dossier as one ZIP: a bordereau (Word) listing every
 * piece with its status and file names, then the pieces themselves (FA, TA,
 * traités, guarantee files, PV, FMP, history), each contributed by the module
 * that holds it through [DossierPieceProvider]. A piece that fails to render is
 * listed as such instead of failing the whole download.
 */
@Service
class DossierExportService(
    private val creditCases: CreditCaseModuleApi,
    private val providers: List<DossierPieceProvider>,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun export(creditCaseId: UUID): DossierExport {
        val case = creditCases.getOrThrow(creditCaseId)
        val pieces = (listOf(conditionsPiece(case)) + providers.flatMap { piecesFrom(it, creditCaseId) }).sortedBy { it.order }
        val bordereau = bordereau(case, pieces)

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val used = mutableSetOf<String>()
            zip.add(used, "00-bordereau-${case.caseNumber}.docx", bordereau)
            pieces.flatMap { it.files }.forEach { zip.add(used, it.path, it.content) }
        }
        return DossierExport("dossier-${case.caseNumber}.zip", out.toByteArray())
    }

    private fun piecesFrom(
        provider: DossierPieceProvider,
        creditCaseId: UUID,
    ): List<DossierPiece> =
        try {
            provider.pieces(creditCaseId)
        } catch (ex: RuntimeException) {
            log.warn("Dossier export: {} failed for case {}", provider.javaClass.simpleName, creditCaseId, ex)
            listOf(DossierPiece(ORDER_FAILED, "Pièce non générée", "Erreur lors de la génération", complete = false))
        }

    private fun conditionsPiece(case: CreditCaseInfo): DossierPiece {
        val rate = case.conditionsDeBanque.tauxInteretPct
        return DossierPiece(
            order = 10,
            label = "Conditions de banque",
            status = if (rate != null) "Renseignées (taux ${percent(rate)})" else "Taux d'intérêt manquant",
            complete = rate != null,
        )
    }

    private fun bordereau(
        case: CreditCaseInfo,
        pieces: List<DossierPiece>,
    ): ByteArray {
        val document = XWPFDocument()
        document.createParagraph().apply {
            alignment = ParagraphAlignment.CENTER
            createRun().apply {
                isBold = true
                fontSize = 16
                setText("BORDEREAU DES PIÈCES DU DOSSIER")
            }
        }
        listOf(
            "Dossier" to case.caseNumber,
            "Client" to case.clientName,
            "Produit" to productLabel(case.productType, case.contractType),
            "Compte" to (case.accountNumber ?: "—"),
            "Édité le" to LocalDateTime.now(clock).format(DATE_TIME),
        ).forEach { (label, value) ->
            document.createParagraph().apply {
                spacingAfter = 0
                createRun().apply {
                    isBold = true
                    setText("$label : ")
                }
                createRun().setText(value)
            }
        }
        document.createParagraph()

        val table = document.createTable(pieces.size + 1, 4)
        table.setWidth("100%")
        listOf("N°", "Pièce", "Statut", "Fichier(s) joint(s)").forEachIndexed { index, title ->
            table.getRow(0).getCell(index).write(title, bold = true)
        }
        pieces.forEachIndexed { index, piece ->
            val row = table.getRow(index + 1)
            row.getCell(0).write("${index + 1}")
            row.getCell(1).write(piece.label)
            row.getCell(2).write(if (piece.complete) piece.status else "${piece.status} (à compléter)")
            row.getCell(3).write(piece.files.joinToString("\n") { it.path }.ifEmpty { "—" })
        }

        val missing = pieces.count { !it.complete }
        document.createParagraph()
        document.createParagraph().createRun().apply {
            isItalic = true
            setText(
                if (missing == 0) {
                    "Toutes les pièces sont complètes."
                } else {
                    "$missing pièce${if (missing > 1) "s" else ""} à compléter."
                },
            )
        }

        return ByteArrayOutputStream().use { out ->
            document.write(out)
            document.close()
            out.toByteArray()
        }
    }

    private fun XWPFTableCell.write(
        text: String,
        bold: Boolean = false,
    ) {
        val paragraph = paragraphs.first()
        text.split("\n").forEachIndexed { index, line ->
            paragraph.createRun().apply {
                isBold = bold
                if (index > 0) addBreak()
                setText(line)
            }
        }
    }

    /** Adds an entry, suffixing a duplicate path so two files never overwrite each other. */
    private fun ZipOutputStream.add(
        used: MutableSet<String>,
        path: String,
        content: ByteArray,
    ) {
        var candidate = path
        var n = 2
        while (!used.add(candidate)) {
            val dot = path.lastIndexOf('.').takeIf { it > path.lastIndexOf('/') } ?: path.length
            candidate = "${path.substring(0, dot)}-$n${path.substring(dot)}"
            n++
        }
        putNextEntry(ZipEntry(candidate))
        write(content)
        closeEntry()
    }

    private fun productLabel(
        productType: ProductType,
        contractType: ContractType?,
    ): String {
        val product =
            when (productType) {
                ProductType.LEASING -> "Leasing"
                ProductType.MC2_MUFFA -> "MC2 / MUFFA"
            }
        return when (contractType) {
            ContractType.AVEC_CONTRAT -> "$product avec contrat"
            ContractType.SANS_CONTRAT -> "$product sans contrat"
            null -> product
        }
    }

    private fun percent(value: BigDecimal): String = "${value.stripTrailingZeros().toPlainString().replace('.', ',')} %"

    private companion object {
        const val ORDER_FAILED = 99
        val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRENCH)
    }
}
