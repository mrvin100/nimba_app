package com.nimba.amortizationschedule.internal

/**
 * One row of an uploaded schedule file, whatever its format: the cell texts in
 * column order and the row's 1-based position in the file (the CSV record number,
 * or the spreadsheet row as Excel numbers it), used to tie errors to the line the
 * analyst sees.
 */
data class TableRow(
    val number: Long,
    val values: List<String>,
) {
    fun isBlank(): Boolean = values.all { it.isBlank() }
}

/**
 * The file format the parser recognized. Each CSV-family value is one of the
 * "Enregistrer sous" exports of Excel 2013–2019; the spreadsheet values are the
 * workbook itself.
 */
enum class ScheduleFileFormat(
    val label: String,
) {
    CSV("CSV"),
    TEXT_UNICODE("Texte Unicode (UTF-16)"),
    XLSX("Classeur Excel (.xlsx)"),
    XLS("Classeur Excel 97-2003 (.xls)"),
}

/**
 * What was detected while reading the file, echoed back in the preview so the
 * analyst can see how it was understood: format, text encoding and column
 * delimiter (CSV family), and for a workbook the sheet that was read among
 * [sheets].
 */
data class ScheduleSourceInfo(
    val format: ScheduleFileFormat,
    val encoding: String? = null,
    val delimiter: Char? = null,
    val sheet: String? = null,
    val sheets: List<String> = emptyList(),
)

/** A file reduced to rows of text, ready for header detection and typed parsing. */
data class ScheduleTable(
    val rows: List<TableRow>,
    val info: ScheduleSourceInfo,
)
