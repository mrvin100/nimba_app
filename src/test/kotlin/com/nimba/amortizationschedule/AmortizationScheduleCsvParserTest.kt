package com.nimba.amortizationschedule

import com.nimba.amortizationschedule.internal.AmortizationScheduleCsvParser
import org.junit.jupiter.api.Test
import java.io.File
import java.math.BigDecimal
import java.nio.charset.Charset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit tests for the CSV parser, run in isolation (no Spring, no database). The
 * valid/invalid example files (NIMBA-14) are used as fixtures alongside inline
 * cases for the structural edge cases.
 */
class AmortizationScheduleCsvParserTest {
    private val parser = AmortizationScheduleCsvParser()
    private val header =
        "numero_echeance;date_echeance;interet;equipement;assurance;tracking;immatriculation;capital;loyer_ht;taxes;loyer_ttc;capital_restant_du"

    private fun parse(content: String) = parser.parse(content.byteInputStream(Charsets.UTF_8))

    private fun ordinaryRow(numero: String) = "$numero;01/05/2026;100;200;300;400;500;1400;1500;100;1600;5000"

    @Test
    fun `parses the valid example file - 24 echeances plus VR, no errors`() {
        val result = parser.parse(File("docs/examples/exemple-echeancier-valide.csv").inputStream())

        assertFalse(result.hasErrors, "valid file should have no parse errors: ${result.errors}")
        assertEquals(25, result.lines.size)
        assertEquals(1, result.lines.count { it.isResidualValue })
        val first = result.lines.first()
        assertEquals("1", first.numeroEcheance)
        assertEquals(BigDecimal("539571122.79"), first.loyerTtc)
    }

    @Test
    fun `the invalid example file surfaces the empty obligatory field`() {
        val result = parser.parse(File("docs/examples/exemple-echeancier-invalide.csv").inputStream())

        assertTrue(result.hasErrors)
        assertTrue(
            result.errors.any { it.column == "capital" },
            "expected an error on the empty capital column: ${result.errors}",
        )
    }

    @Test
    fun `rejects a header that does not match the 12 expected columns`() {
        val result = parse("a;b;c\n1;2;3")

        assertEquals(1, result.errors.size)
        assertTrue(result.lines.isEmpty())
        assertEquals(1L, result.errors.first().lineNumber)
    }

    @Test
    fun `reports an empty obligatory column with its line and column`() {
        val result = parse("$header\n1;01/05/2026;;200;300;400;500;1400;1500;100;1600;5000")

        val error = result.errors.single()
        assertEquals("interet", error.column)
        assertNotNull(error.lineNumber)
        assertTrue(result.lines.isEmpty())
    }

    @Test
    fun `reports a non-numeric value where a number is expected`() {
        val result = parse("$header\n1;01/05/2026;abc;200;300;400;500;1400;1500;100;1600;5000")

        assertTrue(result.errors.any { it.column == "interet" && it.message.contains("non numérique") })
    }

    @Test
    fun `rejects a file with only a header and no data rows`() {
        val result = parse(header)

        assertTrue(result.lines.isEmpty())
        assertTrue(result.errors.any { it.message.contains("aucune ligne") })
    }

    @Test
    fun `accepts the literal VR in numero_echeance with an empty date`() {
        val result = parse("$header\nVR;;46000000;0;0;0;0;0;0;8280000;54280000;")

        assertFalse(result.hasErrors, "${result.errors}")
        val vr = result.lines.single()
        assertTrue(vr.isResidualValue)
        assertNull(vr.dateEcheance)
        assertEquals(BigDecimal("54280000"), vr.loyerTtc)
    }

    @Test
    fun `parses a schedule that has no VR line`() {
        val result = parse("$header\n${ordinaryRow("1")}\n${ordinaryRow("2")}")

        assertFalse(result.hasErrors, "${result.errors}")
        assertEquals(2, result.lines.size)
        assertEquals(0, result.lines.count { it.isResidualValue })
    }

    @Test
    fun `rejects a non-integer, non-VR echeance number`() {
        val result = parse("$header\n1bis;01/05/2026;100;200;300;400;500;1400;1500;100;1600;5000")

        assertTrue(result.errors.any { it.column == "numero_echeance" })
    }

    @Test
    fun `rejects an invalid date`() {
        val result = parse("$header\n1;32/13/2026;100;200;300;400;500;1400;1500;100;1600;5000")

        assertTrue(result.errors.any { it.column == "date_echeance" })
    }

    @Test
    fun `tolerates thousands spaces and a decimal comma in amounts`() {
        val result = parse("$header\n1;01/05/2026;1 234 567,89;200;300;400;500;1400;1500;100;1600;5000")

        assertFalse(result.hasErrors, "${result.errors}")
        assertEquals(BigDecimal("1234567.89"), result.lines.single().interet)
    }

    @Test
    fun `reads a single comma as a thousands separator in a comma-delimited file`() {
        // The real Excel "CSV UTF-8 (comma delimited)" export quotes grouped amounts.
        // A six-digit value like "305,257" must be the integer 305257, not the decimal
        // 305.257 — otherwise capital = equipement+assurance+tracking+immatriculation
        // breaks by hundreds of thousands (the ETS OC ET FRÈRES regression).
        val commaHeader = header.replace(';', ',')
        val row =
            """2,06/01/2026,"23,558,384","70,209,106","5,321,012","1,214,923","305,257","77,050,298","100,608,681","4,240,509","104,849,190","1,942,239,730""""
        val result = parse("$commaHeader\n$row")

        assertFalse(result.hasErrors, "${result.errors}")
        val line = result.lines.single()
        assertEquals(BigDecimal("305257"), line.immatriculation)
        assertEquals(BigDecimal("77050298"), line.capital)
        assertEquals(BigDecimal("23558384"), line.interet)
    }

    @Test
    fun `reads a byte that is neither UTF-8 nor Windows-1252 through the MS-DOS codepage`() {
        // 0x81 is undefined in both UTF-8 and Windows-1252, but it is "ü" in the OEM
        // codepage 850 that Excel's "CSV (MS-DOS)" export writes: the file is read.
        val bytes = "$header\n".toByteArray(Charsets.UTF_8) + ordinaryRow("1").toByteArray(Charsets.UTF_8) + byteArrayOf(0x81.toByte())

        val result = parser.parse(bytes.inputStream())

        // Decoded rather than rejected: the stray character is then reported on its cell.
        assertEquals("OEM 850 (MS-DOS)", result.source?.encoding)
        assertTrue(
            result.errors
                .single()
                .message
                .contains("5000ü"),
            "${result.errors}",
        )
    }

    @Test
    fun `falls back to Windows-1252 for a comma-delimited file saved by an older Excel`() {
        // Older Excel's "CSV (comma delimited)" export has no UTF-8 option: it writes
        // accented headers like "N°" and "Capital restant dû" in the machine's ANSI
        // codepage (Windows-1252 in a French/Western European install) rather than
        // UTF-8, so "°" and "û" are single bytes that are not valid UTF-8 on their own.
        val accentedHeader =
            "N°,Date,Interet,Equipement,Assurance,Tracking,Immatriculation,Capital,Loyer HT,Taxes,Loyer TTC,Capital restant dû"
        val row = "1,01/05/2026,100,200,300,400,500,1400,1500,100,1600,5000"
        val bytes = "$accentedHeader\n$row".toByteArray(Charset.forName("windows-1252"))

        val result = parser.parse(bytes.inputStream())

        assertFalse(result.hasErrors, "${result.errors}")
        assertEquals(1, result.lines.size)
        assertEquals(BigDecimal("5000"), result.lines.single().capitalRestantDu)
    }

    @Test
    fun `optional capital_restant_du may be empty`() {
        val result = parse("$header\n1;01/05/2026;100;200;300;400;500;1400;1500;100;1600;")

        assertFalse(result.hasErrors, "${result.errors}")
        assertNull(result.lines.single().capitalRestantDu)
    }

    @Test
    fun `reads a tab-delimited export`() {
        val tsv = listOf(header, ordinaryRow("1"), ordinaryRow("2")).joinToString("\n") { it.replace(';', '\t') }

        val result = parse(tsv)

        assertFalse(result.hasErrors, "tab-delimited file should parse: ${result.errors}")
        assertEquals(2, result.lines.size)
    }

    @Test
    fun `finds the delimiter even when the first line carries none`() {
        val content =
            listOf(
                "TABLEAU D'AMORTISSEMENT",
                header.replace(';', ','),
                ordinaryRow("1").replace(';', ','),
            ).joinToString("\n")

        val result = parse(content)

        assertFalse(result.hasErrors, "comma file under a title line should parse: ${result.errors}")
        assertEquals(1, result.lines.size)
    }

    @Test
    fun `keeps the semicolon when decimal commas outnumber it`() {
        val row = "1;01/05/2026;100,5;200,5;300,5;400,5;500,5;1402,0;1502,5;100,5;1603,0;5000,5"

        val result = parse("$header\n$row")

        assertFalse(result.hasErrors, "decimal commas must not be taken for the delimiter: ${result.errors}")
        assertEquals(BigDecimal("1603.0"), result.lines.single().loyerTtc)
    }

    @Test
    fun `accepts ISO dates`() {
        val result = parse("$header\n1;2026-05-01;100;200;300;400;500;1400;1500;100;1600;5000")

        assertFalse(result.hasErrors, "ISO date should parse: ${result.errors}")
        assertEquals(java.time.LocalDate.of(2026, 5, 1), result.lines.single().dateEcheance)
    }
}
