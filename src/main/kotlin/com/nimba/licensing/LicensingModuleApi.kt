package com.nimba.licensing

/**
 * The licensing module's public API. The identity module asks it before an
 * account becomes active, since the licence caps how many active accounts the
 * establishment may have.
 */
interface LicensingModuleApi {
    /**
     * Refuses (with a 403 the user can read) when [activeAccountsAfter] active
     * accounts would exceed the installed licence's ceiling. Without a licence
     * (trial, or licensing not configured) there is no ceiling.
     */
    fun checkSeats(activeAccountsAfter: Long)
}
