package com.nimba.licensing.internal

import com.nimba.shared.CurrentUser
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.util.UUID

data class InstallLicenceRequest(
    @field:NotBlank(message = "Collez le texte de la licence")
    @field:Size(max = 4000, message = "Ce texte est trop long pour une licence")
    val token: String,
)

data class LicenceResponse(
    val mode: LicenceMode,
    val readOnly: Boolean,
    val warning: Boolean,
    val endsOn: LocalDate?,
    val daysLeft: Long?,
    val readOnlySince: LocalDate?,
    val licenceId: UUID?,
    val holder: String?,
    val validFrom: LocalDate?,
    val validUntil: LocalDate?,
    val maxUsers: Int?,
)

fun LicenceStatus.toResponse() =
    LicenceResponse(
        mode = mode,
        readOnly = readOnly,
        warning = warning,
        endsOn = endsOn,
        daysLeft = daysLeft,
        readOnlySince = readOnlySince,
        licenceId = terms?.id,
        holder = terms?.holder,
        validFrom = terms?.validFrom,
        validUntil = terms?.validUntil,
        maxUsers = terms?.maxUsers,
    )

/**
 * Every signed-in user reads the licence status (the web app shows a banner when
 * the end is near or Nimba is read-only); only an administrator installs one
 * (the admin path tree requires ROLE_ADMIN in the security config).
 */
@RestController
class LicenceController(
    private val licences: LicenceService,
    private val currentUser: CurrentUser,
) {
    @GetMapping("/licence")
    fun status(): LicenceResponse = licences.status().toResponse()

    @PutMapping("/admin/licence")
    fun install(
        @Valid @RequestBody request: InstallLicenceRequest,
    ): LicenceResponse = licences.install(request.token, currentUser.id()).toResponse()
}
