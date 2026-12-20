package com.nimba.licensing

import com.nimba.licensing.internal.LicenceTerms
import com.nimba.licensing.internal.LicenceToken
import java.time.LocalDate
import java.util.UUID

/**
 * A key pair made for the tests only (it signs nothing real): the endpoint tests
 * run with [TEST_PUBLIC_KEY] as the vendor key and sign their licences with
 * [TEST_PRIVATE_KEY].
 */
const val TEST_PUBLIC_KEY = "MCowBQYDK2VwAyEAdY8I5IVs9m9PAuf1GVp2RCNMUd5TJ2fatN+Psrifb3Y="
const val TEST_PRIVATE_KEY = "MC4CAQAwBQYDK2VwBCIEIC46Kans0O/c2BdPIQAXGeA02CSavb8xs5F+zbiod7eM"

fun testLicence(
    from: LocalDate = LocalDate.now().minusDays(1),
    until: LocalDate = LocalDate.now().plusYears(1),
    users: Int = 50,
    holder: String = "Banque de test",
): String =
    LicenceToken.sign(
        LicenceTerms(UUID.randomUUID(), holder, LocalDate.now(), from, until, users),
        LicenceToken.privateKey(TEST_PRIVATE_KEY),
    )
