package com.nimba.amortizationschedule.internal

import com.nimba.shared.knownCurrencyNameInWords
import com.nimba.shared.toFrenchWords
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The amount of a lettre de change in words, followed by the currency's name:
 * the shared [toFrenchWords] spelling (the one every generated document uses),
 * restricted to the currencies the traité can name. An unknown currency is
 * refused rather than printed as a code, since the spelled amount on a lettre de
 * change has legal weight.
 */
@Component
class AmountToFrenchWordsConverter {
    fun convert(
        amount: Long,
        currency: String,
    ): String {
        require(amount >= 0) { "Le montant ne peut pas être négatif : $amount" }
        require(amount < 1_000_000_000_000L) { "Montant hors de l'intervalle supporté : $amount" }
        val currencyName =
            knownCurrencyNameInWords(currency)
                ?: throw IllegalArgumentException("Devise non supportée pour la conversion en lettres : $currency")
        return "${BigDecimal.valueOf(amount).toFrenchWords()} $currencyName"
    }

    /** Whether [currency] has a French name the lettre de change can print (GNF, USD, EUR). */
    fun supports(currency: String): Boolean = knownCurrencyNameInWords(currency) != null

    /** Rounds to the nearest whole unit (no significant decimals in GNF) then converts. */
    fun convert(
        amount: BigDecimal,
        currency: String,
    ): String = convert(amount.setScale(0, RoundingMode.HALF_UP).longValueExact(), currency)
}
