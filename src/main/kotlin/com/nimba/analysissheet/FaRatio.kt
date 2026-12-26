package com.nimba.analysissheet

import java.math.BigDecimal

/**
 * The five ratios of the FA's « Synthèse des ratios », as the bank's models
 * print them: what is computed, how, and the norm it is judged against. The
 * threshold is the bank's usual value; an admin can override it
 * (`fa_ratio_norm`), the comparison direction never changes.
 */
enum class FaRatio(
    val designation: String,
    val methode: String,
    val comparator: Comparator,
    val defaultThreshold: BigDecimal,
) {
    IMMOBILISATION(
        "Ratio d'immobilisation de l'actif",
        "Actif immobilisé (en valeur nette) / Total bilan",
        Comparator.SUPERIEUR,
        BigDecimal(50),
    ),
    ENDETTEMENT(
        "Ratio d'endettement",
        "Total des dettes / Capitaux propres",
        Comparator.INFERIEUR,
        BigDecimal(50),
    ),
    RENDEMENT_ACTIFS(
        "Ratio de rendement des actifs",
        "Résultat net / Total actif",
        Comparator.SUPERIEUR,
        BigDecimal(10),
    ),
    LIQUIDITE_GENERALE(
        "Liquidité générale",
        "Actif à court terme / Passif à court terme",
        Comparator.SUPERIEUR,
        BigDecimal(100),
    ),
    CROISSANCE_ACTIVITE(
        "Taux de croissance de l'activité",
        "(CA N − CA N-1) / CA N-1",
        Comparator.SUPERIEUR,
        BigDecimal(10),
    ),
    ;

    enum class Comparator(
        val label: String,
    ) {
        SUPERIEUR("Supérieur à"),
        INFERIEUR("Inférieur à"),
    }
}

/** One ratio of a case's FA, computed — [valeurPct] null when a figure it needs is missing. */
data class FaRatioInfo(
    val ratio: FaRatio,
    val designation: String,
    val methode: String,
    /** « Supérieur à 50 % », as printed in the NORMES column. */
    val norme: String,
    val threshold: BigDecimal,
    val valeurPct: BigDecimal?,
    /** Whether [valeurPct] meets the norm; null when it could not be computed. */
    val conforme: Boolean?,
)
