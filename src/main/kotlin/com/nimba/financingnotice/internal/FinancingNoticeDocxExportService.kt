package com.nimba.financingnotice.internal

import com.nimba.financingnotice.FinancingNoticeInfo
import com.nimba.financingnotice.FinancingNoticeModuleApi
import com.nimba.financingnotice.NoticeSignatory
import com.nimba.guarantee.GuaranteeKind
import com.nimba.shared.WordText
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.TableWidthType
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.apache.poi.xwpf.usermodel.XWPFParagraph
import org.apache.poi.xwpf.usermodel.XWPFTable
import org.apache.poi.xwpf.usermodel.XWPFTableCell
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.BigInteger
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** One exported notification, ready to stream back as a download. */
data class FinancingNoticeExport(
    val filename: String,
    val content: ByteArray,
)

/** One run of text within a paragraph, bold or not. */
private data class Segment(
    val text: String,
    val bold: Boolean = false,
)

private fun plain(text: String) = Segment(text)

private fun bold(text: String) = Segment(text, bold = true)

/**
 * Builds the Word (.docx) notification de financement on the bank's leasing
 * model: the reference and date line, the recipient block, the « Objet »
 * line, then the four numbered sections (articulation des concours,
 * garanties retenues, garanties à recueillir under their convention,
 * conditions de banque), the acceptance paragraph and the two signatories.
 * Same page and font conventions as the caution's notification.
 */
@Service
class FinancingNoticeDocxExportService(
    private val notices: FinancingNoticeModuleApi,
    private val objectMapper: ObjectMapper,
) {
    @Transactional(readOnly = true)
    fun export(creditCaseId: UUID): FinancingNoticeExport {
        val notice =
            notices.findByCase(creditCaseId)
                ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune notification de financement pour ce dossier")

        val document = XWPFDocument()
        setUpPage(document)
        render(document, notice)

        val bytes =
            ByteArrayOutputStream().use { out ->
                document.write(out)
                document.close()
                out.toByteArray()
            }
        return FinancingNoticeExport("notification-financement-${notice.caseNumber}.docx", bytes)
    }

    private fun render(
        document: XWPFDocument,
        notice: FinancingNoticeInfo,
    ) {
        val refDate = document.createTable(1, 2)
        refDate.setWidthType(TableWidthType.DXA)
        refDate.setWidth(CONTENT_WIDTH)
        borderless(refDate)
        val half = (CONTENT_WIDTH / 2).toString()
        setCell(refDate.getRow(0).getCell(0), reference(notice), bold = true, alignment = ParagraphAlignment.LEFT, width = half)
        setCell(
            refDate.getRow(0).getCell(1),
            "Conakry, le ${longDate(notice.noticeDate)}",
            bold = true,
            alignment = ParagraphAlignment.RIGHT,
            width = half,
        )
        spacer(document)

        rightBoldLine(document, notice.clientName.uppercase(Locale.FRENCH))
        rightBoldLine(document, "ATTN : ${addressee(notice)}")
        spacer(document)

        mixedParagraph(document, bold("Objet : "), bold("Notification de financement"), alignment = ParagraphAlignment.LEFT)
        spacer(document)

        val salutation = notice.destinataireCivilite ?: "Monsieur"
        paragraph(document, salutation)
        paragraph(
            document,
            "Votre correspondance ci-dessus relative à la demande de financement dans notre institution financière " +
                "a retenu toute notre attention et nous vous en remercions.",
        )
        paragraph(
            document,
            "Y faisant suite, nous avons le plaisir de vous confirmer que notre comité de crédit compétent pour votre " +
                "dossier a marqué son accord pour vos concours aux conditions suivantes :",
        )

        heading(document, "I. ARTICULATION DES CONCOURS :")
        mixedParagraph(document, bold(articulation(notice)))

        val detenues = notice.garanties.filter { it.kind == GuaranteeKind.DETENUE }
        val aRecueillir = notice.garanties.filter { it.kind == GuaranteeKind.A_RECUEILLIR }
        heading(document, "II. GARANTIES RETENUES :")
        if (detenues.isEmpty()) mixedParagraph(document, bold("RAS")) else detenues.forEach { bullet(document, "${it.description} ;") }

        heading(document, "III. GARANTIES A RECUEILLIR :")
        if (aRecueillir.isEmpty()) {
            mixedParagraph(document, bold("RAS"))
        } else {
            notice.conventionGaranties?.let { mixedParagraph(document, bold("${it.label} avec :")) }
            aRecueillir.forEachIndexed { index, guarantee ->
                bullet(document, guarantee.description + if (index == aRecueillir.lastIndex) "." else " ;")
            }
        }

        heading(document, "IV. CONDITIONS DE BANQUE :")
        conditionLines(notice).forEach { (label, value) -> conditionLine(document, label, value) }

        paragraph(document, "")
        mixedParagraph(
            document,
            plain(
                "Pour la bonne règle, nous vous remercions de bien vouloir accuser réception de la présente, en nous " +
                    "retournant la copie ci-jointe, dûment revêtue de votre signature, et précédée de la mention ",
            ),
            bold("« lu et approuvé, bon pour toutes les clauses ci-dessus »."),
        )
        paragraph(document, "Nous restons à votre entière disposition pour toutes informations complémentaires.")
        mixedParagraph(
            document,
            plain(
                "Espérant avoir répondu à vos attentes, nous réitérons nos remerciements pour l'intérêt porté à notre " +
                    "institution et vous prions d'agréer, ",
            ),
            bold("$salutation ${article(notice).lowercase(Locale.FRENCH)} ${notice.destinataireFonction},"),
            plain(" l'expression de nos salutations distinguées."),
        )
        spacer(document)
        val forBank = document.createParagraph()
        forBank.alignment = ParagraphAlignment.CENTER
        addRun(forBank, "POUR $BANK_NAME", bold = true)
        spacer(document)
        signatureBlock(document, notice.signataire1, notice.signataire2)
    }

    /**
     * The letter's own reference, as entered. Unset, the model's blank pattern
     * is printed for the DRI to complete by hand, never a « RAS ».
     */
    private fun reference(notice: FinancingNoticeInfo): String =
        notice.reference ?: "N°/        /AFBG/EXCO/DRI/${notice.noticeDate.format(DateTimeFormatter.ofPattern("uu"))}"

    /** « Le Gérant » / « La Directrice Générale »: the article follows the recipient's civility. */
    private fun addressee(notice: FinancingNoticeInfo): String = "${article(notice)} ${notice.destinataireFonction}"

    private fun article(notice: FinancingNoticeInfo): String =
        if (notice.destinataireCivilite.equals("Madame", ignoreCase = true)) "La" else "Le"

    /**
     * « Le comité marque son accord pour un crédit-bail de GNF … pour
     * l'acquisition de … sur une durée de 24 mois. » The objet is the dossier's
     * own entry; without one the sentence simply goes without it.
     */
    private fun articulation(notice: FinancingNoticeInfo): String {
        val purpose =
            notice.objetFinancement
                ?.trim()
                ?.trimEnd('.')
                ?.takeIf { it.isNotEmpty() }
                ?.let { if (it.startsWith("pour ")) " $it" else " pour $it" }
                .orEmpty()
        val amount = "${notice.currency} ${grouped(notice.articulation.loanAmount)}"
        return "Le comité marque son accord pour un crédit-bail de $amount$purpose " +
            "sur une durée de ${notice.articulation.durationMonths} mois."
    }

    private fun conditionLines(notice: FinancingNoticeInfo): List<Pair<String, String>> {
        val conditions = notice.conditionsDeBanque
        val currency = notice.currency
        val lines = mutableListOf("Taux" to pct(conditions.tauxInteretPct))
        notice.articulation.premierLoyerTtc?.let { lines += "Premier loyer TTC" to "$currency ${grouped(it)} ;" }
        notice.articulation.loyerMensuelHt?.let { lines += "Loyer mensuel HT" to "$currency ${grouped(it)} ;" }
        lines += "Frais de mise en place" to "${pctHt(conditions.fraisMiseEnPlacePct)} ;"
        lines += "Com d'engagement" to "${pctHt(conditions.comEngagementPct)} ;"
        lines += "Frais d'études de dossiers" to "${pctHt(conditions.fraisEtudesPct)} ;"
        fraisDiversItems(conditions.fraisDivers).forEach { lines += it.label to "$currency ${grouped(it.montant)} HT ;" }
        lines += "Durée du leasing" to "${notice.articulation.durationMonths} mois ;"
        lines += "Loyers" to "Mensuel."
        return lines
    }

    private fun signatureBlock(
        document: XWPFDocument,
        left: NoticeSignatory,
        right: NoticeSignatory,
    ) {
        val table = document.createTable(2, 2)
        table.setWidthType(TableWidthType.DXA)
        table.setWidth(CONTENT_WIDTH)
        borderless(table)
        val half = (CONTENT_WIDTH / 2).toString()
        setCell(table.getRow(0).getCell(0), left.titre, bold = true, alignment = ParagraphAlignment.LEFT, width = half)
        setCell(table.getRow(0).getCell(1), right.titre, bold = true, alignment = ParagraphAlignment.RIGHT, width = half)
        setCell(
            table.getRow(1).getCell(0),
            upperCaseUnaccented(left.nom),
            bold = true,
            alignment = ParagraphAlignment.LEFT,
            width = half,
            spacingBefore = SIGNATURE_GAP,
        )
        setCell(
            table.getRow(1).getCell(1),
            upperCaseUnaccented(right.nom),
            bold = true,
            alignment = ParagraphAlignment.RIGHT,
            width = half,
            spacingBefore = SIGNATURE_GAP,
        )
    }

    // ---- POI helpers (same conventions as the caution's notification) ------------------

    private fun setUpPage(document: XWPFDocument) {
        val sectPr = document.document.body.addNewSectPr()
        val pageSize = sectPr.addNewPgSz()
        pageSize.w = BigInteger.valueOf(PAGE_WIDTH.toLong())
        pageSize.h = BigInteger.valueOf(PAGE_HEIGHT.toLong())
        val margins = sectPr.addNewPgMar()
        margins.left = BigInteger.valueOf(MARGIN_LEFT.toLong())
        margins.right = BigInteger.valueOf(MARGIN_RIGHT.toLong())
        margins.top = BigInteger.valueOf(MARGIN_VERTICAL.toLong())
        margins.bottom = BigInteger.valueOf(MARGIN_VERTICAL.toLong())
    }

    private fun addRun(
        paragraph: XWPFParagraph,
        text: String,
        bold: Boolean = false,
    ) {
        val run = paragraph.createRun()
        run.fontFamily = FONT
        run.fontSize = BODY_SIZE
        run.isBold = bold
        run.setText(WordText.typographic(text))
    }

    private fun paragraph(
        document: XWPFDocument,
        text: String,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.BOTH
        p.spacingAfter = SPACING_AFTER
        if (text.isNotEmpty()) addRun(p, text)
    }

    private fun mixedParagraph(
        document: XWPFDocument,
        vararg segments: Segment,
        alignment: ParagraphAlignment = ParagraphAlignment.BOTH,
    ) {
        val p = document.createParagraph()
        p.alignment = alignment
        p.spacingAfter = SPACING_AFTER
        segments.forEach { addRun(p, it.text, bold = it.bold) }
    }

    private fun heading(
        document: XWPFDocument,
        text: String,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.BOTH
        p.spacingBefore = 120
        p.spacingAfter = SPACING_AFTER
        addRun(p, text, bold = true)
    }

    /** « - Caution personnelle … ; » — the model lists guarantees as dashed lines. */
    private fun bullet(
        document: XWPFDocument,
        text: String,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.BOTH
        p.spacingAfter = SPACING_AFTER
        p.indentationLeft = 360
        p.indentationHanging = 360
        addRun(p, "-\t$text")
    }

    /** « - Taux : 14% » — a dashed condition line, its label padded the way the model aligns the colons. */
    private fun conditionLine(
        document: XWPFDocument,
        label: String,
        value: String,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.LEFT
        p.spacingAfter = SPACING_AFTER
        p.indentationLeft = 360
        p.indentationHanging = 360
        addRun(p, "-\t$label\t: $value")
    }

    private fun rightBoldLine(
        document: XWPFDocument,
        text: String,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.RIGHT
        p.spacingAfter = SPACING_AFTER
        addRun(p, text, bold = true)
    }

    private fun spacer(document: XWPFDocument) {
        document.createParagraph()
    }

    private fun setCell(
        cell: XWPFTableCell,
        text: String,
        bold: Boolean = false,
        alignment: ParagraphAlignment = ParagraphAlignment.LEFT,
        width: String? = null,
        spacingBefore: Int = 0,
    ) {
        width?.let {
            cell.widthType = TableWidthType.DXA
            cell.setWidth(it)
        }
        val p = cell.paragraphs.first()
        p.alignment = alignment
        if (spacingBefore > 0) p.spacingBefore = spacingBefore
        addRun(p, text, bold = bold)
    }

    private fun borderless(table: XWPFTable) {
        table.setTopBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto")
        table.setBottomBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto")
        table.setLeftBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto")
        table.setRightBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto")
        table.setInsideHBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto")
        table.setInsideVBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto")
    }

    // ---- Value formatting -------------------------------------------------------------

    /** « 28 Septembre 2026 » — the models capitalize the month. */
    private fun longDate(date: LocalDate): String =
        date
            .format(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.FRENCH))
            .split(" ")
            .joinToString(" ") { word -> word.replaceFirstChar(Char::uppercaseChar) }

    private fun pct(value: BigDecimal?): String = value?.let { "${it.stripTrailingZeros().toPlainString().replace('.', ',')}%" } ?: "RAS"

    private fun pctHt(value: BigDecimal?): String = value?.let { "${pct(it)} HT" } ?: "RAS"

    private fun grouped(amount: BigDecimal): String {
        val symbols = DecimalFormatSymbols(Locale.FRENCH).apply { groupingSeparator = ' ' }
        return DecimalFormat("#,##0", symbols).format(amount.toBigInteger())
    }

    /** The bank's documents print names upper-cased without diacritics. */
    private fun upperCaseUnaccented(text: String): String =
        Normalizer
            .normalize(text, Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .uppercase()

    private fun fraisDiversItems(json: String?): List<FraisDiversItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { objectMapper.readValue<List<FraisDiversItem>>(json) }.getOrDefault(emptyList())
    }

    private data class FraisDiversItem(
        val label: String,
        val montant: BigDecimal,
    )

    private companion object {
        const val FONT = "Tahoma"
        const val BODY_SIZE = 11
        const val SPACING_AFTER = 80
        const val PAGE_WIDTH = 11906
        const val PAGE_HEIGHT = 16838

        // Same margins as the caution's notification: the wider left margin clears
        // the pre-printed band of the bank's letterhead.
        const val MARGIN_LEFT = 2835
        const val MARGIN_RIGHT = 793
        const val MARGIN_VERTICAL = 964
        const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT
        const val SIGNATURE_GAP = 1200
        const val BANK_NAME = "AFRILAND FIRST BANK GUINEE"
        val DIACRITICS = Regex("\\p{Mn}+")
    }
}
