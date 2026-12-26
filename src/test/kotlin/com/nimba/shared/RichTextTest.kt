package com.nimba.shared

import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RichTextTest {
    private val doc =
        """
        {"type":"doc","content":[
          {"type":"paragraph","content":[
            {"type":"text","text":"Société "},
            {"type":"text","text":"créée en 2017","marks":[{"type":"bold"}]}
          ]},
          {"type":"bulletList","content":[
            {"type":"listItem","content":[{"type":"paragraph","content":[{"type":"text","text":"Flotte récente"}]}]},
            {"type":"listItem","content":[{"type":"paragraph","content":[{"type":"text","text":"Contrat domicilié","marks":[{"type":"underline"}]}]}]}
          ]},
          {"type":"orderedList","attrs":{"start":1},"content":[
            {"type":"listItem","content":[{"type":"paragraph","content":[{"type":"text","text":"Premier"}]}]},
            {"type":"listItem","content":[{"type":"paragraph","content":[{"type":"text","text":"Second"}]}]}
          ]},
          {"type":"paragraph"}
        ]}
        """.trimIndent()

    @Test
    fun `reads paragraphs, lists and marks of an editor document`() {
        val lines = RichText.lines(doc)

        assertEquals(5, lines.size)
        assertEquals("Société créée en 2017", lines[0].text)
        assertTrue(lines[0].runs[1].bold)
        assertEquals("•", lines[1].marker)
        assertTrue(lines[2].runs.single().underline)
        assertEquals("2.", lines[4].marker)
        assertEquals("Société créée en 2017\n• Flotte récente\n• Contrat domicilié\n1. Premier\n2. Second", RichText.plainText(doc))
    }

    @Test
    fun `plain text saved before the editor reads one paragraph per line`() {
        val lines = RichText.lines("Ligne une\nLigne deux")

        assertEquals(listOf("Ligne une", "Ligne deux"), lines.map { it.text })
        assertNull(RichText.plainText("  "))
    }

    @Test
    fun `writes Word paragraphs with the formatting, and nothing for an empty text`() {
        XWPFDocument().use { word ->
            assertTrue(RichText.write(doc, { word.createParagraph() }, "Tahoma", 11))
            assertFalse(RichText.write(null, { word.createParagraph() }, "Tahoma", 11))

            assertEquals(5, word.paragraphs.size)
            assertTrue(word.paragraphs[0].runs.any { it.isBold && it.text() == "créée en 2017" })
            assertEquals("•\tFlotte récente", word.paragraphs[1].text)
            assertEquals(
                setOf("Tahoma"),
                word.paragraphs
                    .flatMap { it.runs }
                    .map { it.fontFamily }
                    .toSet(),
            )
        }
    }
}
