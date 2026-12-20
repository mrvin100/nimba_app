package com.nimba.shared

import java.math.BigDecimal

/**
 * Text conventions shared by every generated Word document, taken from the
 * bank's own models.
 */
object WordText {
    /**
     * The models print typographic apostrophes (« d’engagement », « l’offre »),
     * never the straight one a keyboard types. Applied to every run, so fixed
     * prose and entered values read the same way.
     */
    fun typographic(text: String): String = text.replace('\'', '’')

    /** An amount in whole units with a space between thousands: 2 465 552 614. */
    fun grouped(amount: BigDecimal): String {
        val digits = amount.toBigInteger().abs().toString()
        val groups =
            digits
                .reversed()
                .chunked(3)
                .joinToString(" ")
                .reversed()
        return if (amount.signum() < 0) "-$groups" else groups
    }

    /**
     * A bank account as the models print it: an 18-digit account (bank code,
     * agency, account, key) reads « 021 001 0103804401 34 ». Any other shape is
     * printed as entered, since the bank uses several numbering styles.
     */
    fun bankAccount(account: String): String {
        val digits = account.filter { it.isDigit() }
        if (digits.length != 18 || account.any { !it.isDigit() && !it.isWhitespace() }) return account
        return "${digits.substring(0, 3)} ${digits.substring(3, 6)} ${digits.substring(6, 16)} ${digits.substring(16)}"
    }
}
