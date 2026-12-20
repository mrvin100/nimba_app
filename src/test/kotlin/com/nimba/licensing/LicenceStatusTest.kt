package com.nimba.licensing

import com.nimba.licensing.internal.LicenceMode
import com.nimba.licensing.internal.LicenceProperties
import com.nimba.licensing.internal.LicenceStatus
import com.nimba.licensing.internal.LicenceTerms
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LicenceStatusTest {
    private val settings = LicenceProperties(publicKey = TEST_PUBLIC_KEY)
    private val started = LocalDate.of(2027, 1, 1)
    private val licence =
        LicenceTerms(UUID.randomUUID(), "Banque", started, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), 20)

    private fun at(
        day: LocalDate,
        terms: LicenceTerms? = null,
        managed: Boolean = true,
    ) = LicenceStatus.evaluate(managed, terms, started, day, settings)

    @Test
    fun `without a vendor key nothing is restricted`() {
        val status = at(LocalDate.of(2030, 1, 1), managed = false)
        assertEquals(LicenceMode.UNMANAGED, status.mode)
        assertFalse(status.readOnly)
    }

    @Test
    fun `a new installation has 30 days of trial, then becomes read-only`() {
        val first = at(started)
        assertEquals(LicenceMode.TRIAL, first.mode)
        assertEquals(LocalDate.of(2027, 1, 30), first.endsOn)
        assertEquals(29, first.daysLeft)
        assertEquals(LicenceMode.TRIAL, at(LocalDate.of(2027, 1, 30)).mode)

        val after = at(LocalDate.of(2027, 1, 31))
        assertTrue(after.readOnly)
        assertEquals(LocalDate.of(2027, 1, 31), after.readOnlySince)
    }

    @Test
    fun `a licence warns in its last 30 days, keeps working 30 days after, then becomes read-only`() {
        val mid = at(LocalDate.of(2027, 6, 1), licence)
        assertEquals(LicenceMode.ACTIVE, mid.mode)
        assertFalse(mid.warning)

        val near = at(LocalDate.of(2027, 12, 15), licence)
        assertEquals(LicenceMode.ACTIVE, near.mode)
        assertTrue(near.warning)
        assertEquals(16, near.daysLeft)

        val grace = at(LocalDate.of(2028, 1, 10), licence)
        assertEquals(LicenceMode.GRACE, grace.mode)
        assertEquals(LocalDate.of(2028, 1, 30), grace.endsOn)

        val over = at(LocalDate.of(2028, 1, 31), licence)
        assertTrue(over.readOnly)
        assertEquals(LocalDate.of(2028, 1, 31), over.readOnlySince)
    }
}
