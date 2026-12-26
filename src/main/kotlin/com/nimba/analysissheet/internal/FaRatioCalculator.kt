package com.nimba.analysissheet.internal

import com.nimba.analysissheet.FaRatio
import com.nimba.analysissheet.FaRatioInfo
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.util.Locale

/**
 * Computes the FA's ratio synthesis from the bilan and the compte de résultat
 * the analyst captured (1.14.1 and 1.14.2), on the latest exercice (the last
 * year column), and the growth rate from the two latest ones. Rubriques are
 * found by their label, accents, case and spacing ignored, so the seeded
 * SYSCOHADA labels and the slight variants analysts type both match.
 *
 * Pure: no Spring, no I/O — the service and the export both call it.
 */
class FaRatioCalculator(
    private val objectMapper: ObjectMapper,
) {
    fun compute(
        bilanJson: String?,
        compteResultatJson: String?,
        thresholds: Map<FaRatio, BigDecimal>,
    ): List<FaRatioInfo> {
        val bilan = parse(bilanJson)
        val cr = parse(compteResultatJson)

        val actifImmobilise = bilan.latest("total actif immobilise")
        val totalActif = bilan.latest("total general actif", "total general", "total actif", "total bilan")
        val capitauxPropres = bilan.latest("total capitaux propres", "totaux capitaux propres", "capitaux propres")
        val dettesFinancieres = bilan.latest("total dettes financieres") ?: BigDecimal.ZERO
        val passifCirculant = bilan.latest("total passif circulant")
        val tresorerieActif = bilan.latest("total tresorerie actif") ?: BigDecimal.ZERO
        val tresoreriePassif = bilan.latest("total tresorerie passif") ?: BigDecimal.ZERO
        val actifCirculant = bilan.latest("total actif circulant")
        val resultatNet = cr.latest("resultat net") ?: bilan.latest("resultat net de l'exercice", "resultat net")
        val (caN, caN1) = cr.latestTwo("chiffre d'affaires (ca)", "chiffre d'affaires", "ca")

        val values =
            mapOf(
                FaRatio.IMMOBILISATION to ratio(actifImmobilise, totalActif),
                FaRatio.ENDETTEMENT to
                    ratio(passifCirculant?.let { dettesFinancieres + it + tresoreriePassif }, capitauxPropres),
                FaRatio.RENDEMENT_ACTIFS to ratio(resultatNet, totalActif),
                FaRatio.LIQUIDITE_GENERALE to
                    ratio(actifCirculant?.let { it + tresorerieActif }, passifCirculant?.let { it + tresoreriePassif }),
                FaRatio.CROISSANCE_ACTIVITE to if (caN != null && caN1 != null) ratio(caN - caN1, caN1) else null,
            )

        return FaRatio.entries.map { ratio ->
            val threshold = thresholds[ratio] ?: ratio.defaultThreshold
            val value = values[ratio]
            FaRatioInfo(
                ratio = ratio,
                designation = ratio.designation,
                methode = ratio.methode,
                norme = "${ratio.comparator.label} ${threshold.stripTrailingZeros().toPlainString()} %",
                threshold = threshold,
                valeurPct = value,
                conforme =
                    value?.let {
                        when (ratio.comparator) {
                            FaRatio.Comparator.SUPERIEUR -> it > threshold
                            FaRatio.Comparator.INFERIEUR -> it < threshold
                        }
                    },
            )
        }
    }

    private fun ratio(
        numerator: BigDecimal?,
        denominator: BigDecimal?,
    ): BigDecimal? {
        if (numerator == null || denominator == null || denominator.signum() == 0) return null
        return numerator.multiply(HUNDRED).divide(denominator, 0, RoundingMode.HALF_UP)
    }

    private fun parse(json: String?): Statement {
        if (json.isNullOrBlank()) return Statement(emptyMap())
        val content =
            runCatching { objectMapper.readValue<Content>(json) }.getOrNull() ?: return Statement(emptyMap())
        val byLabel =
            content.lines
                .filter { !it.label.isNullOrBlank() }
                .associate { line -> normalize(line.label!!) to line.values.map { amount(it) } }
        return Statement(byLabel)
    }

    private class Statement(
        private val byLabel: Map<String, List<BigDecimal?>>,
    ) {
        /** The last non-empty value of the first label found. */
        fun latest(vararg labels: String): BigDecimal? = latestTwo(*labels).first

        /** The last two values (N, N-1) of the first label found that has N. */
        fun latestTwo(vararg labels: String): Pair<BigDecimal?, BigDecimal?> {
            for (label in labels) {
                val values = byLabel[normalize(label)] ?: continue
                val lastIndex = values.indexOfLast { it != null }
                if (lastIndex < 0) continue
                return values[lastIndex] to values.getOrNull(lastIndex - 1)
            }
            return null to null
        }
    }

    private data class Line(
        val label: String? = null,
        val values: List<String?> = emptyList(),
    )

    private data class Content(
        val lines: List<Line> = emptyList(),
    )

    companion object {
        private val HUNDRED = BigDecimal(100)

        internal fun normalize(label: String): String =
            Normalizer
                .normalize(label, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(Locale.FRENCH)
                .replace('’', '\'')
                .replace(Regex("[-–]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        /**
         * « 1 250 000 », « 1.250.000 », « -1 280 », « (1 280) » → the
         * amount; blank, « - » or « RAS » → null.
         */
        internal fun amount(raw: String?): BigDecimal? {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return null
            val negative = text.startsWith("-") || (text.startsWith("(") && text.endsWith(")"))
            val digits = text.filter { it.isDigit() || it == ',' }.replace(',', '.')
            if (digits.isEmpty() || digits == ".") return null
            val value = digits.toBigDecimalOrNull() ?: return null
            return if (negative) value.negate() else value
        }
    }
}
