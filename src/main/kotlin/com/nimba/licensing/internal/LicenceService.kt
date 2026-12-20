package com.nimba.licensing.internal

import com.nimba.licensing.LicensingModuleApi
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.security.PublicKey
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Works out the installation's licence status, installs a licence sent by an
 * administrator, and enforces the ceiling on active accounts. Verification is
 * entirely offline: a licence is valid when the vendor's key signed it.
 */
@Service
class LicenceService(
    private val settings: LicenceProperties,
    private val states: LicenceStateRepository,
    private val clock: Clock,
) : LicensingModuleApi {
    private val log = LoggerFactory.getLogger(javaClass)

    private val publicKey: PublicKey? =
        settings.publicKey.takeIf { it.isNotBlank() }?.let { LicenceToken.publicKey(it) }.also {
            if (it == null) log.warn("No licence public key configured: licensing is not managed on this installation.")
        }

    @Volatile
    private var cached: Pair<String, LicenceTerms>? = null

    @Transactional
    fun status(): LicenceStatus {
        val state = load()
        val today = today(state)
        return LicenceStatus.evaluate(
            managed = publicKey != null,
            terms = state.token?.let { terms(it) },
            firstStarted = state.firstStartedAt.atZone(clock.zone).toLocalDate(),
            today = today,
            settings = settings,
        )
    }

    @Transactional
    fun install(
        token: String,
        installedBy: UUID,
    ): LicenceStatus {
        val key =
            publicKey
                ?: throw ResponseStatusException(HttpStatus.CONFLICT, "Les licences ne sont pas gérées sur cette installation.")
        val terms =
            try {
                LicenceToken.verify(token, key)
            } catch (ex: InvalidLicenceException) {
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, ex.message, ex)
            }
        val state = load()
        val today = today(state)
        if (terms.validFrom.isAfter(today)) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Cette licence commence le ${terms.validFrom.format(FRENCH_DATE)} : installez-la à partir de cette date.",
            )
        }
        if (today.isAfter(terms.validUntil.plusDays(settings.graceDays))) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Cette licence a pris fin le ${terms.validUntil.format(FRENCH_DATE)}.",
            )
        }
        state.token = token.filterNot { it.isWhitespace() }
        state.installedAt = clock.instant()
        state.installedBy = installedBy
        log.info("Licence {} installed for {} until {}", terms.id, terms.holder, terms.validUntil)
        return status()
    }

    @Transactional
    override fun checkSeats(activeAccountsAfter: Long) {
        val status = status()
        val terms = status.terms ?: return
        if (status.mode != LicenceMode.UNMANAGED && activeAccountsAfter > terms.maxUsers) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "La licence de Nimba permet ${terms.maxUsers} comptes actifs. Suspendez ou révoquez un compte, " +
                    "ou demandez une licence pour plus d'utilisateurs.",
            )
        }
    }

    private fun load(): LicenceState =
        states.findById(LicenceState.SINGLETON_ID).orElseGet {
            val now = clock.instant()
            states.save(LicenceState(firstStartedAt = now, lastSeenAt = now))
        }

    /**
     * Today, never earlier than the latest day this installation has seen: putting
     * the computer's clock back does not bring an ended licence back to life.
     */
    private fun today(state: LicenceState): LocalDate {
        val now = clock.instant()
        if (now.isAfter(state.lastSeenAt.plus(SEEN_RESOLUTION))) state.lastSeenAt = now
        return maxOf(now, state.lastSeenAt).atZone(clock.zone).toLocalDate()
    }

    private fun terms(token: String): LicenceTerms? {
        cached?.let { (cachedToken, terms) -> if (cachedToken == token) return terms }
        val key = publicKey ?: return null
        return try {
            LicenceToken.verify(token, key).also { cached = token to it }
        } catch (ex: InvalidLicenceException) {
            // A licence signed by another key (the vendor key changed) no longer counts.
            log.warn("The installed licence does not verify: {}", ex.message)
            null
        }
    }

    companion object {
        private val SEEN_RESOLUTION: Duration = Duration.ofMinutes(10)
        val FRENCH_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    }
}
