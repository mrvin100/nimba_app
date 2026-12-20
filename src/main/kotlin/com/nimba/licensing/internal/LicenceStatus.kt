package com.nimba.licensing.internal

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class LicenceMode {
    /** No vendor key on this installation: licensing is not managed, nothing is restricted. */
    UNMANAGED,

    /** No licence yet, within the trial period. */
    TRIAL,

    /** A licence covers today. */
    ACTIVE,

    /** The licence has ended but its grace period still allows everything. */
    GRACE,

    /** Trial or grace is over: Nimba can be read but nothing can be changed. */
    READ_ONLY,
}

data class LicenceStatus(
    val mode: LicenceMode,
    val terms: LicenceTerms?,
    /** Last day of the current mode (trial, licence or grace); null when unmanaged or read-only. */
    val endsOn: LocalDate?,
    val daysLeft: Long?,
    /** True when users should be told the end is near (always during trial and grace). */
    val warning: Boolean,
    /** First read-only day. */
    val readOnlySince: LocalDate?,
) {
    val readOnly: Boolean get() = mode == LicenceMode.READ_ONLY

    companion object {
        /** Where an installation stands on [today], given its licence (if any) and when it started. */
        fun evaluate(
            managed: Boolean,
            terms: LicenceTerms?,
            firstStarted: LocalDate,
            today: LocalDate,
            settings: LicenceProperties,
        ): LicenceStatus {
            if (!managed) return LicenceStatus(LicenceMode.UNMANAGED, null, null, null, false, null)
            if (terms == null) {
                val trialEnd = firstStarted.plusDays(settings.trialDays - 1)
                return if (!today.isAfter(trialEnd)) {
                    LicenceStatus(LicenceMode.TRIAL, null, trialEnd, days(today, trialEnd), true, null)
                } else {
                    LicenceStatus(LicenceMode.READ_ONLY, null, null, null, true, trialEnd.plusDays(1))
                }
            }
            val graceEnd = terms.validUntil.plusDays(settings.graceDays)
            return when {
                !today.isAfter(terms.validUntil) -> {
                    val left = days(today, terms.validUntil)
                    LicenceStatus(LicenceMode.ACTIVE, terms, terms.validUntil, left, left < settings.warningDays, null)
                }
                !today.isAfter(graceEnd) -> LicenceStatus(LicenceMode.GRACE, terms, graceEnd, days(today, graceEnd), true, null)
                else -> LicenceStatus(LicenceMode.READ_ONLY, terms, null, null, true, graceEnd.plusDays(1))
            }
        }

        private fun days(
            from: LocalDate,
            to: LocalDate,
        ): Long = ChronoUnit.DAYS.between(from, to)
    }
}
