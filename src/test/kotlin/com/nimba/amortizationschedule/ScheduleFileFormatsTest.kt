package com.nimba.amortizationschedule

import com.nimba.amortizationschedule.internal.AmortizationScheduleCsvParser
import com.nimba.amortizationschedule.internal.ParseResult
import com.nimba.amortizationschedule.internal.ScheduleFileFormat
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.FormulaError
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.nio.charset.Charset
import java.time.LocalDate
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * One test per file an analyst can produce from Excel 2013–2019 with "Enregistrer
 * sous", plus the workbook itself. Every variant carries the same ETS OC ET FRÈRES
 * schedule (24 échéances + VR), with the accented French headers that make the
 * encodings differ ("Intérêt", "Capital restant dû"/"dü"), under a parameter
 * block like the bank's real TA files.
 */
class ScheduleFileFormatsTest {
    private val parser = AmortizationScheduleCsvParser()

    /** The canonical example's data rows, as lists of cells (dot decimals, dd/MM/yyyy dates). */
    private val dataRows: List<List<String>> =
        File("docs/examples/exemple-echeancier-valide.csv")
            .readLines()
            .drop(1)
            .filter { it.isNotBlank() }
            .map { it.split(';') }

    private fun header(crd: String = "Capital restant dû") =
        listOf(
            "N°",
            "Date",
            "Intérêt",
            "Equipement",
            "Assurance",
            "Tracking",
            "Immatriculation",
            "Capital",
            "Loyer HT",
            "Taxes",
            "Loyer TTC",
            crd,
        )

    private val parameterBlock =
        listOf(
            listOf("", "", "", "", "", "", "", "", "", "", "LEASING", ""),
            listOf("Prix Equipement", "", "2300000000", "", "", "", "", "", "", "", "Bénéficiaire", "OUSMANE CAMARA"),
            listOf("Périodicité", "", "Mensuelle", "", "", "", "", "", "", "", "", ""),
        )

    private fun text(
        delimiter: String,
        lineEnd: String = "\r\n",
        crd: String = "Capital restant dû",
        decimalComma: Boolean = false,
    ): String {
        val rows =
            parameterBlock + listOf(header(crd)) + dataRows.map { row -> if (decimalComma) row.map { it.replace('.', ',') } else row }
        return rows.joinToString(lineEnd) { it.joinToString(delimiter) } + lineEnd
    }

    private fun assertOcEtFreres(
        result: ParseResult,
        format: ScheduleFileFormat,
    ) {
        assertFalse(result.hasErrors, "should parse cleanly: ${result.errors}")
        assertEquals(25, result.lines.size, "24 échéances + VR")
        val first = result.lines.first()
        assertEquals("1", first.numeroEcheance)
        assertEquals(LocalDate.of(2026, 5, 1), first.dateEcheance)
        assertEquals(0, first.loyerTtc.compareTo(BigDecimal("539571122.79")))
        assertEquals(0, first.capitalRestantDu!!.compareTo(BigDecimal("2019290027.60")))
        assertEquals(1, result.lines.count { it.isResidualValue })
        assertEquals(format, result.source?.format)
    }

    @Test
    fun `CSV with semicolons in the Windows ANSI codepage (French Excel, CSV delimite)`() {
        val bytes = text(";", decimalComma = true).toByteArray(Charset.forName("windows-1252"))

        val result = parser.parse(bytes)

        assertOcEtFreres(result, ScheduleFileFormat.CSV)
        assertEquals(';', result.source?.delimiter)
        assertEquals("Windows-1252 (ANSI)", result.source?.encoding)
    }

    @Test
    fun `CSV UTF-8 with a byte-order mark and commas (Excel 2016 and later)`() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text(",").toByteArray(Charsets.UTF_8)

        val result = parser.parse(bytes)

        assertOcEtFreres(result, ScheduleFileFormat.CSV)
        assertEquals("UTF-8", result.source?.encoding)
    }

    @Test
    fun `CSV Macintosh in Mac Roman with lone carriage returns`() {
        val bytes = text(";", lineEnd = "\r", decimalComma = true).toByteArray(Charset.forName("x-MacRoman"))

        val result = parser.parse(bytes)

        assertOcEtFreres(result, ScheduleFileFormat.CSV)
        assertEquals("Mac Roman", result.source?.encoding)
    }

    @Test
    fun `CSV MS-DOS in the OEM codepage 850, where the u-umlaut is the byte 0x81`() {
        val bytes = text(";", crd = "Capital restant dü", decimalComma = true).toByteArray(Charset.forName("IBM850"))

        val result = parser.parse(bytes)

        assertOcEtFreres(result, ScheduleFileFormat.CSV)
        assertEquals("OEM 850 (MS-DOS)", result.source?.encoding)
    }

    @Test
    fun `tab-delimited text in the Windows ANSI codepage`() {
        val bytes = text("\t", decimalComma = true).toByteArray(Charset.forName("windows-1252"))

        val result = parser.parse(bytes)

        assertOcEtFreres(result, ScheduleFileFormat.CSV)
        assertEquals('\t', result.source?.delimiter)
    }

    @Test
    fun `Unicode text in UTF-16 little-endian with its byte-order mark`() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text("\t", decimalComma = true).toByteArray(Charsets.UTF_16LE)

        val result = parser.parse(bytes)

        assertOcEtFreres(result, ScheduleFileFormat.TEXT_UNICODE)
        assertEquals("UTF-16", result.source?.encoding)
    }

    /** A workbook like the bank's TA files: a cover sheet without the table, then the schedule sheet. */
    private fun workbook(
        workbook: Workbook,
        breakCell: Boolean = false,
    ): ByteArray {
        workbook.use { book ->
            book
                .createSheet("Paramètres")
                .createRow(0)
                .createCell(0)
                .setCellValue("Simulation")
            val sheet = book.createSheet("24 Mois")
            val dateStyle = book.createCellStyle().apply { dataFormat = book.creationHelper.createDataFormat().getFormat("dd/mm/yyyy") }
            var rowIndex = 0
            parameterBlock.forEach { cells ->
                val row = sheet.createRow(rowIndex++)
                cells.forEachIndexed { i, value -> if (value.isNotEmpty()) row.createCell(i).setCellValue(value) }
            }
            val headerRow = sheet.createRow(rowIndex++)
            header().forEachIndexed { i, value -> headerRow.createCell(i).setCellValue(value) }
            dataRows.forEach { cells ->
                val row = sheet.createRow(rowIndex++)
                cells.forEachIndexed { i, value ->
                    val cell = row.createCell(i)
                    when {
                        value.isEmpty() -> Unit
                        i == 0 && value == "VR" -> cell.setCellValue("VR")
                        i == 0 -> cell.setCellValue(value.toDouble())
                        i == 1 -> {
                            val (d, m, y) = value.split('/').map { it.toInt() }
                            cell.setCellValue(LocalDate.of(y, m, d))
                            cell.cellStyle = dateStyle
                        }
                        else -> cell.setCellValue(value.toDouble())
                    }
                }
            }
            if (breakCell) sheet.getRow(parameterBlock.size + 3).getCell(10).setCellErrorValue(FormulaError.REF.code)
            sheet.createRow(rowIndex).createCell(0).setCellValue("TOTAL")
            return ByteArrayOutputStream().use { out ->
                book.write(out)
                out.toByteArray()
            }
        }
    }

    @Test
    fun `reads an xlsx workbook through its cell values, on the sheet that holds the table`() {
        val result = parser.parse(workbook(XSSFWorkbook()))

        assertOcEtFreres(result, ScheduleFileFormat.XLSX)
        assertEquals("24 Mois", result.source?.sheet)
        assertEquals(listOf("Paramètres", "24 Mois"), result.source?.sheets)
    }

    @Test
    fun `reads an Excel 97-2003 xls workbook`() {
        val result = parser.parse(workbook(HSSFWorkbook()))

        assertOcEtFreres(result, ScheduleFileFormat.XLS)
    }

    @Test
    fun `reads the sheet the analyst names, and refuses an unknown one clearly`() {
        val bytes = workbook(XSSFWorkbook())

        val named = parser.parse(bytes, sheet = "24 Mois")
        assertOcEtFreres(named, ScheduleFileFormat.XLSX)

        val unknown = parser.parse(bytes, sheet = "36 Mois")
        assertTrue(unknown.fatal)
        assertContains(unknown.errors.single().message, "36 Mois")
    }

    @Test
    fun `reports a broken Excel cell with what Excel shows`() {
        val result = parser.parse(workbook(XSSFWorkbook(), breakCell = true))

        val error = assertNotNull(result.errors.firstOrNull { it.column == "loyer_ttc" }, "${result.errors}")
        assertContains(error.message, "#REF!")
    }
}
