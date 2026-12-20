package com.nimba.licensing.internal

import com.nimba.shared.ApiProperties
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Once the trial or the licence's grace period is over, Nimba becomes read-only:
 * every change to the API is refused with a 403 the web app shows as is. Signing
 * in and out, one's own profile, notifications and installing a new licence stay
 * open, so an administrator can always put things right.
 */
@Component
class ReadOnlyLicenceFilter(
    private val licences: LicenceService,
    api: ApiProperties,
) : OncePerRequestFilter() {
    private val base = api.basePath
    private val open = listOf("$base/auth/", "$base/admin/licence", "$base/notifications")

    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        if (request.method in READS) return true
        val path = request.requestURI.removePrefix(request.contextPath)
        return !path.startsWith("$base/") || open.any { path.startsWith(it) }
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val status = licences.status()
        if (!status.readOnly) {
            chain.doFilter(request, response)
            return
        }
        val since = status.readOnlySince?.format(LicenceService.FRENCH_DATE)
        val reason = if (status.terms == null) "La période d'essai de Nimba est terminée" else "La licence de Nimba a pris fin"
        response.status = HttpStatus.FORBIDDEN.value()
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        response.characterEncoding = Charsets.UTF_8.name()
        response.writer.write(
            """{"type":"about:blank","title":"Nimba en lecture seule","status":403,""" +
                """"detail":"$reason : Nimba est en lecture seule depuis le $since. """ +
                """Un administrateur peut installer une nouvelle licence.","code":"licence.read-only"}""",
        )
    }

    companion object {
        private val READS = setOf("GET", "HEAD", "OPTIONS")
    }
}
