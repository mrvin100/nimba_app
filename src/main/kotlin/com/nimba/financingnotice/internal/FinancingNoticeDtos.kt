package com.nimba.financingnotice.internal

import com.nimba.amortizationschedule.ScheduleSummary
import com.nimba.creditcase.ConditionsDeBanqueInfo
import com.nimba.creditcase.GuaranteeConvention
import com.nimba.financingnotice.FinancingNoticeInfo
import com.nimba.financingnotice.NoticeSignatory
import com.nimba.financingnotice.SaveFinancingNoticeCommand
import com.nimba.pv.PvGuaranteeSnapshot
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class NoticeSignatoryRequest(
    @field:NotBlank
    @field:Size(max = 150, message = "150 caractères maximum")
    val nom: String,
    @field:NotBlank
    @field:Size(max = 150, message = "150 caractères maximum")
    val titre: String,
    @field:Size(max = 20, message = "20 caractères maximum")
    val civilite: String? = null,
)

data class FinancingNoticeRequest(
    @field:Size(max = 100, message = "100 caractères maximum")
    val reference: String? = null,
    @field:NotNull
    val noticeDate: LocalDate?,
    @field:NotBlank
    @field:Size(max = 100, message = "100 caractères maximum")
    val destinataireFonction: String,
    @field:Size(max = 20, message = "20 caractères maximum")
    val destinataireCivilite: String? = null,
    @field:Size(max = 500, message = "500 caractères maximum")
    val objetFinancement: String? = null,
    val conventionGaranties: GuaranteeConvention? = null,
    @field:Valid
    @field:NotNull
    val signataire1: NoticeSignatoryRequest?,
    @field:Valid
    @field:NotNull
    val signataire2: NoticeSignatoryRequest?,
)

internal fun FinancingNoticeRequest.toCommand(
    creditCaseId: UUID,
    actorId: UUID,
): SaveFinancingNoticeCommand =
    SaveFinancingNoticeCommand(
        creditCaseId = creditCaseId,
        actorId = actorId,
        reference = reference,
        noticeDate = requireNotNull(noticeDate),
        destinataireFonction = destinataireFonction,
        destinataireCivilite = destinataireCivilite,
        objetFinancement = objetFinancement,
        conventionGaranties = conventionGaranties,
        signataire1 = requireNotNull(signataire1).toSignatory(),
        signataire2 = requireNotNull(signataire2).toSignatory(),
    )

private fun NoticeSignatoryRequest.toSignatory(): NoticeSignatory = NoticeSignatory(nom, titre, civilite)

data class FinancingNoticeResponse(
    val id: UUID,
    val creditCaseId: UUID,
    val reference: String?,
    val noticeDate: LocalDate,
    val destinataireFonction: String,
    val destinataireCivilite: String?,
    val objetFinancement: String?,
    val conventionGaranties: GuaranteeConvention?,
    val signataire1: NoticeSignatory,
    val signataire2: NoticeSignatory,
    val createdAt: Instant,
    val updatedAt: Instant,
    val caseNumber: String,
    val clientName: String,
    val currency: String,
    val articulation: ScheduleSummary,
    val garanties: List<PvGuaranteeSnapshot>,
    val conditionsDeBanque: ConditionsDeBanqueInfo,
)

internal fun FinancingNoticeInfo.toResponse(): FinancingNoticeResponse =
    FinancingNoticeResponse(
        id = id,
        creditCaseId = creditCaseId,
        reference = reference,
        noticeDate = noticeDate,
        destinataireFonction = destinataireFonction,
        destinataireCivilite = destinataireCivilite,
        objetFinancement = objetFinancement,
        conventionGaranties = conventionGaranties,
        signataire1 = signataire1,
        signataire2 = signataire2,
        createdAt = createdAt,
        updatedAt = updatedAt,
        caseNumber = caseNumber,
        clientName = clientName,
        currency = currency,
        articulation = articulation,
        garanties = garanties,
        conditionsDeBanque = conditionsDeBanque,
    )
