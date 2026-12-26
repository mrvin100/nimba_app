package com.nimba.shared

import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.UnderlinePatterns
import org.apache.poi.xwpf.usermodel.XWPFParagraph
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

/**
 * The formatted text of the FA's writing zones (synthèses, points forts,
 * présentation du fournisseur…), as the editor saves it: a ProseMirror (Tiptap)
 * document limited to paragraphs, bulleted and numbered lists, and bold, italic
 * and underline. Text saved before the editor existed is plain text and reads
 * as one paragraph per line.
 *
 * Parsing never fails: anything that is not such a document is plain text.
 */
object RichText {
    data class Run(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
    )

    /**
     * One printed line: a paragraph, or a list item with its marker (« • » or
     * « 3. ») and its nesting [level] (0 for a top-level item or a paragraph).
     */
    data class Line(
        val runs: List<Run>,
        val marker: String? = null,
        val level: Int = 0,
    ) {
        val text: String get() = runs.joinToString("") { it.text }
    }

    private val mapper = JsonMapper.builder().build()

    fun lines(content: String?): List<Line> {
        if (content.isNullOrBlank()) return emptyList()
        val doc = parseDoc(content) ?: return content.lines().map { Line(listOf(Run(it))) }
        val out = mutableListOf<Line>()
        doc.path("content").forEach { block(it, 0, out) }
        // Trailing empty paragraphs the editor leaves behind print nothing.
        while (out.isNotEmpty() && out.last().text.isBlank() && out.last().marker == null) out.removeAt(out.lastIndex)
        return out
    }

    /** The text without its formatting, one line per paragraph or list item. */
    fun plainText(content: String?): String? =
        lines(content)
            .joinToString("\n") { line -> (line.marker?.let { "$it " } ?: "") + line.text }
            .takeIf { it.isNotBlank() }

    /**
     * Writes [content] as Word paragraphs, each made by [newParagraph] (a body
     * paragraph, or a paragraph of a table cell) and styled in [font] at [size].
     * Returns false when there was nothing to write.
     */
    fun write(
        content: String?,
        newParagraph: () -> XWPFParagraph,
        font: String,
        size: Int,
    ): Boolean {
        val lines = lines(content)
        if (lines.isEmpty()) return false
        lines.forEach { line ->
            val paragraph = newParagraph()
            paragraph.alignment = ParagraphAlignment.BOTH
            if (line.marker != null) {
                paragraph.indentationLeft = INDENT * (line.level + 1)
                paragraph.indentationHanging = INDENT
                styled(paragraph.createRun(), "${line.marker}\t", Run(""), font, size)
            }
            line.runs.forEach { run -> styled(paragraph.createRun(), run.text, run, font, size) }
        }
        return true
    }

    private fun styled(
        target: org.apache.poi.xwpf.usermodel.XWPFRun,
        text: String,
        run: Run,
        font: String,
        size: Int,
    ) {
        target.fontFamily = font
        target.fontSize = size
        target.isBold = run.bold
        target.isItalic = run.italic
        if (run.underline) target.underline = UnderlinePatterns.SINGLE
        val parts = WordText.typographic(text).split('\n')
        parts.forEachIndexed { index, part ->
            if (index > 0) target.addBreak()
            target.setText(part, index)
        }
    }

    private fun parseDoc(content: String): JsonNode? {
        val trimmed = content.trimStart()
        if (!trimmed.startsWith("{")) return null
        val node = runCatching { mapper.readTree(trimmed) }.getOrNull() ?: return null
        return node.takeIf { it.path("type").asString("") == "doc" }
    }

    private fun block(
        node: JsonNode,
        level: Int,
        out: MutableList<Line>,
    ) {
        when (node.path("type").asString("")) {
            "paragraph", "heading" -> out += Line(inline(node))
            "bulletList" -> listItems(node, level, out) { "•" }
            "orderedList" -> {
                val start = node.path("attrs").path("start").asInt(1)
                listItems(node, level, out) { index -> "${start + index}." }
            }
            else -> node.path("content").forEach { block(it, level, out) }
        }
    }

    private fun listItems(
        list: JsonNode,
        level: Int,
        out: MutableList<Line>,
        marker: (Int) -> String,
    ) {
        list.path("content").forEachIndexed { index, item ->
            var first = true
            item.path("content").forEach { child ->
                val type = child.path("type").asString("")
                if (type == "paragraph" && first) {
                    out += Line(inline(child), marker(index), level)
                    first = false
                } else if (type == "paragraph") {
                    out += Line(inline(child), null, level + 1)
                } else {
                    block(child, level + 1, out)
                }
            }
            if (first) out += Line(emptyList(), marker(index), level)
        }
    }

    private fun inline(node: JsonNode): List<Run> =
        node.path("content").mapNotNull { child ->
            when (child.path("type").asString("")) {
                "text" -> {
                    val marks: Set<String> = buildSet { child.path("marks").forEach { add(it.path("type").asString("")) } }
                    Run(
                        text = child.path("text").asString(""),
                        bold = "bold" in marks,
                        italic = "italic" in marks,
                        underline = "underline" in marks,
                    )
                }
                "hardBreak" -> Run("\n")
                else -> null
            }
        }

    /** 0.63 cm, Word's default list indent, in twips. */
    private const val INDENT = 360
}
