package com.nimba.licensing

import com.nimba.licensing.internal.InvalidLicenceException
import com.nimba.licensing.internal.LicenceToken
import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LicenceTokenTest {
    private val key = LicenceToken.publicKey(TEST_PUBLIC_KEY)

    @Test
    fun `a signed licence verifies and gives back its terms, even split over lines`() {
        val token = testLicence(users = 12, holder = "Afriland First Bank Guinée")
        val terms = LicenceToken.verify(token.chunked(40).joinToString("\n  "), key)
        assertEquals("Afriland First Bank Guinée", terms.holder)
        assertEquals(12, terms.maxUsers)
    }

    @Test
    fun `a changed payload, another vendor's key or random text is refused`() {
        val token = testLicence(users = 12)
        val (payload, signature) = token.split('.')
        val decoded = String(Base64.getUrlDecoder().decode(payload)).replace("maxUsers=12", "maxUsers=999")
        val forged = Base64.getUrlEncoder().withoutPadding().encodeToString(decoded.toByteArray()) + "." + signature
        assertFailsWith<InvalidLicenceException> { LicenceToken.verify(forged, key) }

        val otherKey = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().public
        assertFailsWith<InvalidLicenceException> { LicenceToken.verify(token, otherKey) }

        assertFailsWith<InvalidLicenceException> { LicenceToken.verify("bonjour", key) }
        assertFailsWith<InvalidLicenceException> { LicenceToken.verify("%%%.%%%", key) }
    }
}
