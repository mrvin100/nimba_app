package com.nimba.analysissheet

import com.nimba.analysissheet.internal.FaRatioCalculator
import org.junit.jupiter.api.Test
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FaRatioCalculatorTest {
    private val calculator = FaRatioCalculator(jacksonObjectMapper())

    private val bilan =
        """{"years":["2024","2025"],"lines":[
          {"label":"Total Actif immobilisé","values":["400","600"]},
          {"label":"Total Actif circulant","values":["200","300"]},
          {"label":"Total Trésorerie-Actif","values":["","100"]},
          {"label":"TOTAL GENERAL ACTIF","values":["600","1 000"]},
          {"label":"Totaux Capitaux propres","values":["300","500"]},
          {"label":"Total Dettes financières","values":["","100"]},
          {"label":"Total Passif circulant","values":["300","400"]}
        ]}"""

    private val compteResultat =
        """{"years":["2024","2025"],"lines":[
          {"label":"Chiffre d'affaires (CA)","values":["800","1 000"]},
          {"label":"Résultat net","values":["50","120"]}
        ]}"""

    private fun valueOf(
        ratios: List<FaRatioInfo>,
        ratio: FaRatio,
    ) = ratios.first { it.ratio == ratio }

    @Test
    fun `computes the five ratios on the latest exercice and judges them against the norms`() {
        val ratios = calculator.compute(bilan, compteResultat, emptyMap())

        assertEquals(BigDecimal(60), valueOf(ratios, FaRatio.IMMOBILISATION).valeurPct)
        assertEquals(true, valueOf(ratios, FaRatio.IMMOBILISATION).conforme)
        // (100 + 400) / 500
        assertEquals(BigDecimal(100), valueOf(ratios, FaRatio.ENDETTEMENT).valeurPct)
        assertEquals(false, valueOf(ratios, FaRatio.ENDETTEMENT).conforme)
        assertEquals(BigDecimal(12), valueOf(ratios, FaRatio.RENDEMENT_ACTIFS).valeurPct)
        // (300 + 100) / 400
        assertEquals(BigDecimal(100), valueOf(ratios, FaRatio.LIQUIDITE_GENERALE).valeurPct)
        assertEquals(false, valueOf(ratios, FaRatio.LIQUIDITE_GENERALE).conforme)
        assertEquals(BigDecimal(25), valueOf(ratios, FaRatio.CROISSANCE_ACTIVITE).valeurPct)
        assertEquals("Supérieur à 50 %", valueOf(ratios, FaRatio.IMMOBILISATION).norme)
    }

    @Test
    fun `an overridden norm changes the verdict, a missing figure leaves the ratio blank`() {
        val ratios = calculator.compute(bilan, null, mapOf(FaRatio.ENDETTEMENT to BigDecimal(150)))

        assertEquals(true, valueOf(ratios, FaRatio.ENDETTEMENT).conforme)
        assertEquals("Inférieur à 150 %", valueOf(ratios, FaRatio.ENDETTEMENT).norme)
        assertNull(valueOf(ratios, FaRatio.CROISSANCE_ACTIVITE).valeurPct)
        assertNull(valueOf(ratios, FaRatio.CROISSANCE_ACTIVITE).conforme)
    }
}
