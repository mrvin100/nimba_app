package com.nimba.shared

import org.junit.jupiter.api.Test
import java.math.BigDecimal
import kotlin.test.assertEquals

class WordTextTest {
    @Test
    fun `apostrophes become typographic`() {
        assertEquals("Com. d’engagement, l’offre", WordText.typographic("Com. d'engagement, l'offre"))
    }

    @Test
    fun `amounts group thousands with a space`() {
        assertEquals("2 465 552 614", WordText.grouped(BigDecimal("2465552614")))
        assertEquals("500", WordText.grouped(BigDecimal("500")))
    }

    @Test
    fun `an 18-digit account reads like the bank's models, any other shape stays as entered`() {
        assertEquals("021 001 0103804401 34", WordText.bankAccount("021001010380440134"))
        assertEquals("021 001 0103804401 34", WordText.bankAccount("021 001 0103804401 34"))
        assertEquals("0102386501-90", WordText.bankAccount("0102386501-90"))
        assertEquals("0101788201 05", WordText.bankAccount("0101788201 05"))
    }
}
