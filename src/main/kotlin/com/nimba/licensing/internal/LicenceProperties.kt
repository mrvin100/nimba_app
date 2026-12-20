package com.nimba.licensing.internal

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Licensing settings. [publicKey] is the vendor's Ed25519 public key (X.509,
 * base64) that every licence must be signed against; when it is blank, licensing
 * is not managed on this installation and nothing is restricted.
 */
@ConfigurationProperties("nimba.licence")
data class LicenceProperties(
    val publicKey: String = "",
    /** How long a new installation works fully without a licence. */
    val trialDays: Long = 30,
    /** How long a licence keeps working fully after its end date. */
    val graceDays: Long = 30,
    /** How long before the end date users are warned. */
    val warningDays: Long = 30,
)
