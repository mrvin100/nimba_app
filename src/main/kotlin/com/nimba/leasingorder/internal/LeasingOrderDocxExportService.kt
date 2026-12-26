package com.nimba.leasingorder.internal

import com.nimba.client.ClientInfo
import com.nimba.leasingorder.LeasingOrderInfo
import com.nimba.leasingorder.LeasingOrderKind
import com.nimba.leasingorder.LeasingOrderModuleApi
import com.nimba.leasingorder.OrderSignatory
import com.nimba.shared.BankIdentityProperties
import com.nimba.shared.WordText
import org.apache.poi.xwpf.usermodel.BreakType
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

/** One exported bon, ready to stream back as a download. */
data class LeasingOrderExport(
    val filename: String,
    val content: ByteArray,
)

/**
 * Builds the Word (.docx) bon de commande and bon à livrer on the bank's
 * leasing models. The three parties are printed from their single entry: the
 * bank's identity (bailleur), the client record (locataire) and the supplier
 * referential (fournisseur); the bon de commande carries the bank's standard
 * conditions d'achat on its second page.
 */
@Service
class LeasingOrderDocxExportService(
    private val orders: LeasingOrderModuleApi,
    private val bank: BankIdentityProperties,
) {
    @Transactional(readOnly = true)
    fun export(
        creditCaseId: UUID,
        kind: LeasingOrderKind,
    ): LeasingOrderExport {
        val order =
            orders.find(creditCaseId, kind)
                ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun ${kind.title.lowercase()} pour ce dossier")
        val document = XWPFDocument()
        setUpPage(document)
        when (kind) {
            LeasingOrderKind.BON_COMMANDE -> renderPurchaseOrder(document, order)
            LeasingOrderKind.BON_A_LIVRER -> renderDeliveryNote(document, order)
        }
        val bytes =
            ByteArrayOutputStream().use { out ->
                document.write(out)
                document.close()
                out.toByteArray()
            }
        val prefix = if (kind == LeasingOrderKind.BON_COMMANDE) "bon-de-commande" else "bon-a-livrer"
        return LeasingOrderExport("$prefix-${order.caseNumber}.docx", bytes)
    }

    // ---- Bon de commande -----------------------------------------------------------------

    private fun renderPurchaseOrder(
        document: XWPFDocument,
        order: LeasingOrderInfo,
    ) {
        title(document, "BON DE COMMANDE")
        centered(document, "Réf : CONTRAT DE LEASING N° ${contractNumber(order)}", bold = true)
        spacer(document)

        partyHeading(document, "BAILLEUR")
        paragraph(document, lessorDescription(order))
        partyHeading(document, "LOCATAIRE")
        paragraph(document, lesseeDescription(order.client))
        partyHeading(document, "FOURNISSEUR")
        paragraph(document, supplierDescription(order))

        paragraph(document, "Le Bailleur n'est responsable que des commandes qu'il a personnellement passées.")
        paragraph(
            document,
            "Le fournisseur s'engage à ne procéder à la livraison du matériel ci-dessous décrit qu'après avoir expressément " +
                "reçu de la part du Bailleur, le BON A DELIVRER affecté à cet effet et en présence de celui-ci. En cas de " +
                "violation de cette exigence, il engage personnellement sa responsabilité.",
        )
        equipmentTable(document, order)
        spacer(document)
        paragraph(
            document,
            "Vous voudriez bien accepter les conditions d'achat indiquées au verso en nous retournant, dès réception de la " +
                "présente commande, l'accusé de réception ci-joint, daté et signé.",
            bold = true,
        )
        paragraph(
            document,
            "Nous programmerons votre règlement (dans un compte domicilié dans nos livres) après réception des documents suivants :",
        )
        val addressee = "DESTINATAIRE : ${upper(bank.legalName)} POUR COMPTE DE LA SOCIETE ${upper(order.client.raisonSociale)}"
        numbered(document, "1.", "La Facture, en quatre exemplaires, établie comme suit :")
        centered(document, addressee, bold = true)
        numbered(document, "2.", "Procès-verbal de réception dûment signé par vous-même et le Locataire.")
        numbered(
            document,
            "3.",
            "Numéro de série du matériel s'il s'agit d'un matériel non immatriculé ou s'il s'agit d'un matériel immatriculé, " +
                "photocopie de la Carte grise dûment libellée comme suit :",
        )
        centered(document, addressee, bold = true)
        centered(document, "Et portant l'inscription « NON VALABLE POUR TRANSFERT »", bold = true)
        order.conditionsReglement?.let { conditions ->
            val lines = conditions.lines().map { it.trim() }.filter { it.isNotEmpty() }
            lines.forEachIndexed { index, line ->
                mixed(
                    document,
                    if (index == 0) "Condition de règlement : " else "",
                    line,
                    labelBold = true,
                    indent = index > 0,
                )
            }
        }
        right(document, "Fait à Conakry, le ${shortDate(order.documentDate)}")
        paragraph(document, "Document à conserver par le Fournisseur", bold = true)
        centered(document, "Pour le Bailleur", bold = true)
        signatureBlock(document, order.signataire1, order.signataire2)

        pageBreak(document)
        title(document, "CONDITIONS D'ACHAT")
        PURCHASE_CONDITIONS.forEach { (label, text) ->
            if (label.isEmpty()) bulletLine(document, text) else mixed(document, "$label : ", text, labelBold = true)
        }
        spacer(document)
        right(document, "Pour le Fournisseur (cachet et signature)", bold = true)
    }

    // ---- Bon à livrer --------------------------------------------------------------------

    private fun renderDeliveryNote(
        document: XWPFDocument,
        order: LeasingOrderInfo,
    ) {
        title(document, "BON A LIVRER")
        centered(document, "CONTRAT DE LEASING N° ${contractNumber(order)}", bold = true)
        spacer(document)
        paragraph(document, supplierDescription(order))
        right(document, "FOURNISSEUR", bold = true)
        paragraph(document, lesseeDescription(order.client))
        right(document, "LOCATAIRE", bold = true)
        spacer(document)
        paragraph(document, "Messieurs,")
        paragraph(
            document,
            "Nous vous autorisons expressément à procéder à la livraison du matériel indiqué ci-après au Locataire désigné ci-dessus :",
        )
        equipmentTable(document, order)
        spacer(document)
        paragraph(document, "Dans l'attente, veuillez agréer, Messieurs, l'expression de nos salutations distinguées.")
        right(document, "Fait à Conakry, le ${shortDate(order.documentDate)}.")
        spacer(document)
        signatureBlock(document, order.signataire1, order.signataire2)
    }

    // ---- Parties -------------------------------------------------------------------------

    /** Unset, the model's blank is printed for a hand-written number, never a « RAS ». */
    private fun contractNumber(order: LeasingOrderInfo): String = order.numeroContratLeasing ?: "……………"

    private fun lessorDescription(order: LeasingOrderInfo): String {
        fun signatory(s: OrderSignatory) = listOfNotNull(abbreviation(s.civilite), s.nom).joinToString(" ") + ", ${s.titre}"
        return "${upper(bank.legalName)}, au capital de ${bank.capital}${bank.registrationClause()}, représentée " +
            "respectivement par ${signatory(order.signataire1)} et ${signatory(order.signataire2)}, dûment habilités aux " +
            "fins des présentes et de leurs suites."
    }

    /** The client from its own record: one entry, also read by the cautions and the FA. */
    private fun lesseeDescription(client: ClientInfo): String =
        buildString {
            append("La société « ${client.raisonSociale} »")
            client.formeJuridique?.let { append(" $it") }
            client.capitalSocial?.let { append(" au capital de $it") }
            client.adressePhysique?.let { append(" dont le siège est situé à $it") }
            client.rccm?.let { append(", immatriculée au Registre du Commerce et du Crédit Mobilier sous le numéro $it") }
            client.principalDirigeant?.let { nom ->
                append(", représentée aux présentes par ")
                append(client.fonctionDirigeant?.let { "son $it, " } ?: "")
                append("$nom, lequel agit en vertu des pouvoirs à lui conférés à cet effet")
            }
            append(".")
        }

    private fun supplierDescription(order: LeasingOrderInfo): String =
        order.supplier?.legalDescription() ?: "Fournisseur à désigner sur le dossier."

    // ---- Shared blocks -------------------------------------------------------------------

    private fun equipmentTable(
        document: XWPFDocument,
        order: LeasingOrderInfo,
    ) {
        val table = document.createTable(2, 3)
        table.setWidthType(TableWidthType.DXA)
        table.setWidth(CONTENT_WIDTH)
        listOf("Matériel", "Date prévisionnelle de livraison", "Prix TTC").forEachIndexed { index, header ->
            setCell(table.getRow(0).getCell(index), header, bold = true, alignment = ParagraphAlignment.CENTER)
        }
        setCell(table.getRow(1).getCell(0), order.materiel)
        setCell(table.getRow(1).getCell(1), order.dateLivraison?.let { shortDate(it) } ?: "RAS", alignment = ParagraphAlignment.CENTER)
        setCell(
            table.getRow(1).getCell(2),
            order.prixTtc?.let { "${grouped(it)} ${order.currency}" } ?: "RAS",
            alignment = ParagraphAlignment.CENTER,
        )
    }

    private fun signatureBlock(
        document: XWPFDocument,
        left: OrderSignatory,
        right: OrderSignatory,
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
            upper(left.nom),
            bold = true,
            alignment = ParagraphAlignment.LEFT,
            width = half,
            spacingBefore = SIGNATURE_GAP,
        )
        setCell(
            table.getRow(1).getCell(1),
            upper(right.nom),
            bold = true,
            alignment = ParagraphAlignment.RIGHT,
            width = half,
            spacingBefore = SIGNATURE_GAP,
        )
    }

    // ---- POI helpers ---------------------------------------------------------------------

    private fun setUpPage(document: XWPFDocument) {
        val sectPr = document.document.body.addNewSectPr()
        val pageSize = sectPr.addNewPgSz()
        pageSize.w = BigInteger.valueOf(PAGE_WIDTH.toLong())
        pageSize.h = BigInteger.valueOf(PAGE_HEIGHT.toLong())
        val margins = sectPr.addNewPgMar()
        margins.left = BigInteger.valueOf(MARGIN.toLong())
        margins.right = BigInteger.valueOf(MARGIN.toLong())
        margins.top = BigInteger.valueOf(MARGIN.toLong())
        margins.bottom = BigInteger.valueOf(MARGIN.toLong())
    }

    private fun addRun(
        paragraph: XWPFParagraph,
        text: String,
        bold: Boolean = false,
        size: Int = BODY_SIZE,
        underline: Boolean = false,
    ) {
        val run = paragraph.createRun()
        run.fontFamily = FONT
        run.fontSize = size
        run.isBold = bold
        if (underline) run.underline = org.apache.poi.xwpf.usermodel.UnderlinePatterns.SINGLE
        run.setText(WordText.typographic(text))
    }

    private fun title(
        document: XWPFDocument,
        text: String,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.CENTER
        p.spacingAfter = 120
        addRun(p, text, bold = true, size = TITLE_SIZE, underline = true)
    }

    private fun partyHeading(
        document: XWPFDocument,
        text: String,
    ) {
        val p = document.createParagraph()
        p.spacingBefore = 120
        p.spacingAfter = 40
        addRun(p, text, bold = true, underline = true)
    }

    private fun paragraph(
        document: XWPFDocument,
        text: String,
        bold: Boolean = false,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.BOTH
        p.spacingAfter = SPACING_AFTER
        addRun(p, text, bold = bold)
    }

    private fun mixed(
        document: XWPFDocument,
        label: String,
        text: String,
        labelBold: Boolean,
        indent: Boolean = false,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.BOTH
        p.spacingAfter = SPACING_AFTER
        if (indent) p.indentationLeft = 2400
        if (label.isNotEmpty()) addRun(p, label, bold = labelBold)
        addRun(p, text)
    }

    private fun numbered(
        document: XWPFDocument,
        marker: String,
        text: String,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.BOTH
        p.spacingAfter = SPACING_AFTER
        p.indentationLeft = 360
        p.indentationHanging = 360
        addRun(p, "$marker\t$text")
    }

    private fun bulletLine(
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

    private fun centered(
        document: XWPFDocument,
        text: String,
        bold: Boolean = false,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.CENTER
        p.spacingAfter = SPACING_AFTER
        addRun(p, text, bold = bold)
    }

    private fun right(
        document: XWPFDocument,
        text: String,
        bold: Boolean = false,
    ) {
        val p = document.createParagraph()
        p.alignment = ParagraphAlignment.RIGHT
        p.spacingAfter = SPACING_AFTER
        addRun(p, text, bold = bold)
    }

    private fun spacer(document: XWPFDocument) {
        document.createParagraph()
    }

    private fun pageBreak(document: XWPFDocument) {
        document.createParagraph().createRun().addBreak(BreakType.PAGE)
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

    // ---- Formatting ----------------------------------------------------------------------

    private fun shortDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("dd/MM/uuuu"))

    private fun grouped(amount: BigDecimal): String {
        val symbols = DecimalFormatSymbols(Locale.FRENCH).apply { groupingSeparator = ' ' }
        return DecimalFormat("#,##0", symbols).format(amount.toBigInteger())
    }

    /** The bank's documents print names upper-cased without diacritics. */
    private fun upper(text: String): String =
        Normalizer
            .normalize(text, Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .uppercase()

    private fun abbreviation(civility: String?): String? =
        when (civility?.trim()?.lowercase()) {
            "monsieur" -> "M."
            "madame" -> "Mme"
            else -> null
        }

    private companion object {
        const val FONT = "Tahoma"
        const val BODY_SIZE = 10
        const val TITLE_SIZE = 14
        const val SPACING_AFTER = 80
        const val PAGE_WIDTH = 11906
        const val PAGE_HEIGHT = 16838
        const val MARGIN = 1134
        const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN
        const val SIGNATURE_GAP = 1000
        val DIACRITICS = Regex("\\p{Mn}+")

        /** The bank's standard conditions d'achat, printed on the bon de commande's second page. */
        val PURCHASE_CONDITIONS: List<Pair<String, String>> =
            listOf(
                "Article 1" to
                    "Le matériel décrit au recto, propriété exclusive du Bailleur, fait l'objet d'un contrat de leasing en " +
                    "faveur du Locataire désigné.",
                "Article 2" to "Le fournisseur s'engage :",
                "" to
                    "à remettre au Bailleur le cahier des charges conclu entre lui et le locataire comportant entre autres " +
                    "les prix, délais et conditions de paiement et d'utilisation du matériel ;",
                "" to "à livrer le matériel en bon état de marche au lieu et date indiqués ;",
                "" to
                    "à apposer sur le matériel la ou les plaques de propriété jointes à la présente commande. Le Bailleur se " +
                    "réserve le droit de procéder par ses propres moyens à l'apposition de ces plaques ;",
                "" to
                    "à signer avec le Locataire, au moment de la livraison, un procès-verbal de réception attestant que le " +
                    "matériel est conforme à la commande et livré en bon état. Dans l'hypothèse où le matériel ne ferait " +
                    "l'objet que d'une livraison partielle ou de réserves formulées par le Locataire, et mentionnées au " +
                    "procès-verbal de réception, le Bailleur ne règlera qu'une fraction du prix fixé par le Locataire, le " +
                    "solde du prix étant acquitté lors de la réception définitive constatée par un nouveau procès-verbal " +
                    "autorisant le paiement intégral.",
                "Article 3" to
                    "Ce ou ces procès-verbaux doivent être adressés, dans les meilleurs délais par le Fournisseur au Bailleur.",
                "Article 4" to
                    "La réception de tous les documents prévus au recto, au titre des « MODALITES DE REGLEMENT », est une " +
                    "condition suspensive du règlement par le Bailleur.",
                "Article 5" to
                    "Le Fournisseur accepte que les recours de nature technique qui pourraient être exercés contre lui par le " +
                    "Bailleur en qualité d'acheteur, à l'exception toutefois de toute action qui aurait pour effet d'entraîner " +
                    "la résolution de la vente, le soient valablement par le Locataire, mandataire du Bailleur, pendant toute " +
                    "la durée du contrat de leasing, notamment en ce qui concerne les garanties dont bénéficiera le matériel.",
                "Article 6" to
                    "La présente commande est soumise à la condition résolutoire de la réception correcte du matériel par le " +
                    "Locataire. En conséquence :",
                "" to
                    "en cas de non-signature du procès-verbal de réception par le futur Locataire pour quelque cause que ce " +
                    "soit, au plus tard à la date prévisionnelle indiquée sur le bon de commande ;",
                "" to
                    "en cas de signature irrégulière de ce procès-verbal de réception, telle que : signature avant réception " +
                    "effective du matériel, réception concernant du matériel autre que celui prévu à la commande, réception " +
                    "en un lieu autre que celui prévu au contrat ;",
                "" to
                    "la présente commande sera annulée de plein droit à la demande du Bailleur, sans aucune formalité. Le " +
                    "Bailleur se trouvera de ce fait dégagé de toute obligation vis-à-vis du Fournisseur. En cas de versement " +
                    "d'un ou de plusieurs acomptes par le Bailleur au Fournisseur, ce dernier en devra restitution intégrale " +
                    "au Bailleur.",
                "Article 7" to
                    "Le Fournisseur est tenu de communiquer au Bailleur toutes informations relatives aux conditions " +
                    "d'utilisation et d'entretien du matériel acquis aux fins de leasing. Celles-ci feront, avec d'autres " +
                    "exigences que le Bailleur se réserve le droit d'ajouter, l'objet de l'Annexe I relative aux cahiers des " +
                    "charges du contrat de leasing susmentionné.",
                "Article 8" to
                    "Tout litige pouvant naître par le fait ou à l'occasion de l'exécution de la présente commande sera de la " +
                    "compétence des tribunaux de Conakry.",
                "Article 9" to
                    "L'acceptation sans réserve des présentes conditions d'achat écarte toute clause contraire pouvant être " +
                    "stipulée dans les documents du Fournisseur. La validité de la commande du Bailleur est soumise à cette " +
                    "acceptation.",
            )
    }
}
