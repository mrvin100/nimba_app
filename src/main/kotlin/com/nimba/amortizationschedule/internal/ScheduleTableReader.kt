package com.nimba.amortizationschedule.internal

import org.apache.commons.csv.CSVFormat
import org.apache.poi.EncryptedDocumentException
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.FormulaError
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.usermodel.WorkbookFactory
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.time.format.DateTimeFormatter

/**
 * Turns the raw bytes of an uploaded schedule into rows of text, for every format
 * an analyst can produce from Excel 2013–2019:
 *
 * - **CSV (délimité par des virgules)** — the machine's ANSI codepage (Windows-1252
 *   on a French install) and its list separator, `;` in French, `,` in English;
 * - **CSV UTF-8** — Excel 2016 and later, with a byte-order mark;
 * - **CSV (Macintosh)** — Mac Roman, lines ended by a lone carriage return;
 * - **CSV (MS-DOS)** — the OEM codepage 850 (where "ü" is the byte 0x81);
 * - **Texte (séparateur : tabulation)** — ANSI, tab-delimited;
 * - **Texte Unicode** — UTF-16 little-endian with a byte-order mark, tab-delimited;
 * - the workbook itself, **.xlsx** (Excel 2007 and later) or **.xls** (97-2003).
 *
 * Encodings and delimiters are not guessed blindly: each plausible combination is
 * tried in order and the first that reveals the schedule's header row ([isHeader])
 * wins, so an accented or sparse parameter block above the table cannot mislead
 * it. A workbook is read through its cell types — numbers and dates arrive as
 * values, never as locale-formatted text — and the sheet holding the header is
 * picked unless the analyst named one.
 */
class ScheduleTableReader(
    private val isHeader: (TableRow) -> Boolean,
) {
    fun read(
        bytes: ByteArray,
        sheet: String? = null,
    ): ScheduleTable =
        when {
            bytes.startsWith(ZIP_MAGIC) -> readWorkbook(bytes, ScheduleFileFormat.XLSX, sheet)
            bytes.startsWith(OLE2_MAGIC) -> readWorkbook(bytes, ScheduleFileFormat.XLS, sheet)
            else -> readText(bytes)
        }

    // ---- CSV / text exports -------------------------------------------------------

    private fun readText(bytes: ByteArray): ScheduleTable {
        val candidates = textCandidates(bytes)
        if (candidates.isEmpty()) throw CharacterCodingException()
        var fallback: ScheduleTable? = null
        for ((charset, content) in candidates) {
            val format = if (charset.name().startsWith("UTF-16")) ScheduleFileFormat.TEXT_UNICODE else ScheduleFileFormat.CSV
            val table = detectDelimiter(content, format, charset) ?: continue
            if (table.rows.any(isHeader)) return table
            if (fallback == null) fallback = table
        }
        return fallback ?: throw IllegalArgumentException("Aucun séparateur de colonnes exploitable.")
    }

    /**
     * The encodings to try, in order. A byte-order mark settles it (UTF-8, UTF-16
     * LE/BE). Without one, text full of NUL bytes is UTF-16; otherwise strict UTF-8,
     * then the three single-byte codepages Excel writes (Windows-1252, OEM 850, Mac
     * Roman), keeping only those that decode the bytes.
     */
    private fun textCandidates(bytes: ByteArray): List<Pair<Charset, String>> {
        val bom =
            when {
                bytes.startsWith(UTF8_BOM) -> StandardCharsets.UTF_8 to UTF8_BOM.size
                bytes.startsWith(UTF16LE_BOM) -> StandardCharsets.UTF_16LE to UTF16LE_BOM.size
                bytes.startsWith(UTF16BE_BOM) -> StandardCharsets.UTF_16BE to UTF16BE_BOM.size
                else -> null
            }
        if (bom != null) {
            val (charset, skip) = bom
            return listOfNotNull(decodeStrict(bytes.copyOfRange(skip, bytes.size), charset)?.let { charset to it })
        }
        val nulRatio = if (bytes.isEmpty()) 0.0 else bytes.count { it == 0.toByte() }.toDouble() / bytes.size
        val order =
            if (nulRatio > UTF16_NUL_RATIO) {
                val leading = bytes.firstOrNull() == 0.toByte()
                listOf(if (leading) StandardCharsets.UTF_16BE else StandardCharsets.UTF_16LE)
            } else {
                listOf(StandardCharsets.UTF_8) + SINGLE_BYTE_CHARSETS
            }
        return order.mapNotNull { charset -> decodeStrict(bytes, charset)?.let { charset to it } }
    }

    private fun decodeStrict(
        bytes: ByteArray,
        charset: Charset,
    ): String? =
        try {
            charset
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            null
        }

    /**
     * Picks the column delimiter among `;`, `,`, tab and `|`. Candidates are tried in
     * order of how often they appear in the first lines (the parameter block above the
     * table can be sparse, so the first line alone is not enough), and the first one
     * that yields a recognizable header wins. Without any header, the most frequent
     * candidate is kept so the usual "header not found" error is reported. Null when
     * no candidate can even be parsed as CSV.
     */
    private fun detectDelimiter(
        content: String,
        format: ScheduleFileFormat,
        charset: Charset,
    ): ScheduleTable? {
        val sample =
            content
                .lineSequence()
                .filter { it.isNotBlank() }
                .take(DELIMITER_SAMPLE_LINES)
                .joinToString("\n")
        val candidates =
            DELIMITER_CANDIDATES
                .map { it to sample.count { char -> char == it } }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .map { it.first }
                .ifEmpty { listOf(';') }
        var fallback: ScheduleTable? = null
        for (candidate in candidates) {
            val rows = runCatching { csvRows(content, candidate) }.getOrNull() ?: continue
            val table = ScheduleTable(rows, ScheduleSourceInfo(format, encoding = charsetLabel(charset), delimiter = candidate))
            if (rows.any(isHeader)) return table
            if (fallback == null) fallback = table
        }
        return fallback
    }

    private fun csvRows(
        content: String,
        delimiter: Char,
    ): List<TableRow> {
        val format =
            CSVFormat.DEFAULT
                .builder()
                .setDelimiter(delimiter)
                .setIgnoreSurroundingSpaces(true)
                .setTrim(true)
                .get()
        return format.parse(StringReader(content)).use { parser ->
            parser.records.map { record -> TableRow(record.recordNumber, record.values().map { it.orEmpty() }) }
        }
    }

    private fun charsetLabel(charset: Charset): String =
        when (charset.name()) {
            "UTF-8" -> "UTF-8"
            "UTF-16LE", "UTF-16BE" -> "UTF-16"
            "windows-1252" -> "Windows-1252 (ANSI)"
            "IBM850" -> "OEM 850 (MS-DOS)"
            "x-MacRoman" -> "Mac Roman"
            else -> charset.name()
        }

    // ---- Workbooks ----------------------------------------------------------------

    private fun readWorkbook(
        bytes: ByteArray,
        format: ScheduleFileFormat,
        requestedSheet: String?,
    ): ScheduleTable =
        try {
            WorkbookFactory.create(ByteArrayInputStream(bytes)).use { workbook ->
                val sheets = (0 until workbook.numberOfSheets).map { workbook.getSheetAt(it) }
                val names = sheets.map { it.sheetName }
                val chosen =
                    if (requestedSheet != null) {
                        sheets.firstOrNull { it.sheetName.trim() == requestedSheet.trim() }
                            ?: throw ScheduleReadException(
                                "La feuille « $requestedSheet » n'existe pas dans ce classeur (feuilles : ${names.joinToString(", ")}).",
                            )
                    } else {
                        sheets.firstOrNull { sheet -> sheetRows(sheet).any(isHeader) } ?: sheets.first()
                    }
                ScheduleTable(sheetRows(chosen), ScheduleSourceInfo(format, sheet = chosen.sheetName, sheets = names))
            }
        } catch (_: EncryptedDocumentException) {
            throw ScheduleReadException("Le classeur est protégé par un mot de passe : enregistrez-en une copie sans mot de passe.")
        }

    private fun sheetRows(sheet: Sheet): List<TableRow> =
        sheet.mapNotNull { row ->
            val last = row.lastCellNum.toInt()
            if (last <= 0) return@mapNotNull null
            TableRow(row.rowNum + 1L, (0 until last).map { index -> row.getCell(index)?.let(::cellText).orEmpty() })
        }

    /**
     * A cell as the text the parser expects: numbers in plain decimal notation
     * (exactly the value Excel stores, never its display rounding), dates in ISO
     * form, formulas by their last computed value, errors as Excel shows them
     * (`#REF!`) so the analyst sees which cell is broken.
     */
    private fun cellText(cell: Cell): String {
        val type = if (cell.cellType == CellType.FORMULA) cell.cachedFormulaResultType else cell.cellType
        return when (type) {
            CellType.NUMERIC ->
                if (DateUtil.isCellDateFormatted(cell)) {
                    cell.localDateTimeCellValue.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
                } else {
                    plain(cell.numericCellValue)
                }
            CellType.STRING -> cell.stringCellValue.trim()
            CellType.BOOLEAN -> cell.booleanCellValue.toString()
            CellType.ERROR -> runCatching { FormulaError.forInt(cell.errorCellValue).string }.getOrDefault("#ERREUR")
            else -> ""
        }
    }

    private fun plain(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private companion object {
        val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        val OLE2_MAGIC = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())
        val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val UTF16LE_BOM = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        val UTF16BE_BOM = byteArrayOf(0xFE.toByte(), 0xFF.toByte())
        val SINGLE_BYTE_CHARSETS: List<Charset> =
            listOf("windows-1252", "IBM850", "x-MacRoman").map { Charset.forName(it) }
        val DELIMITER_CANDIDATES = listOf(';', ',', '\t', '|')
        const val DELIMITER_SAMPLE_LINES = 40
        const val UTF16_NUL_RATIO = 0.2
    }
}

/** A file that is a recognizable format but cannot be read as asked, with a message for the analyst. */
class ScheduleReadException(
    message: String,
) : RuntimeException(message)
