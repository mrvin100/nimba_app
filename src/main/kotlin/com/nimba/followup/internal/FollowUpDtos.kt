package com.nimba.followup.internal

import com.nimba.workflow.WorkflowStatus
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** Where the dossier stands after the comité, and what the caller may do next. */
data class FollowUpStateResponse(
    val creditCaseId: UUID,
    val status: WorkflowStatus,
    val pvFinal: Boolean,
    val fmpGenerated: Boolean,
    val pieces: List<SignedPieceResponse>,
    /** Labels of the pieces still without a scan. */
    val missingScans: List<String>,
    val canOpenSignature: Boolean,
    val canEditPieces: Boolean,
    val canDeclareSigned: Boolean,
    val canReview: Boolean,
    val canConfirmSetup: Boolean,
    val canClose: Boolean,
    val miseEnPlace: FollowUpStepResponse?,
    val cloture: FollowUpStepResponse?,
    val repayment: RepaymentResponse?,
)

data class SignedPieceResponse(
    val id: UUID,
    val label: String,
    val position: Int,
    val received: Boolean,
    val fileName: String?,
    val contentType: String?,
    val sizeBytes: Long?,
    val receivedAt: Instant?,
    val receivedByName: String?,
)

data class FollowUpStepResponse(
    val date: LocalDate,
    val byName: String?,
    val note: String?,
)

/** The planned échéancier (from the TA), read against today's date. */
data class RepaymentResponse(
    val echeancesTotal: Int,
    val echeancesEchues: Int,
    val prochaineEcheance: RepaymentLineResponse?,
    val capitalRestantDu: BigDecimal?,
    val lignes: List<RepaymentLineResponse>,
)

data class RepaymentLineResponse(
    val numero: String,
    val date: LocalDate?,
    val loyerTtc: BigDecimal,
    val capital: BigDecimal,
    val interet: BigDecimal,
    val capitalRestantDu: BigDecimal?,
    val echue: Boolean,
)

data class SignedPieceRequest(
    @field:NotBlank
    @field:Size(max = 200)
    val label: String,
)

data class FollowUpReturnRequest(
    @field:NotBlank
    val comment: String,
)

data class FollowUpSetupRequest(
    val date: LocalDate,
)

data class FollowUpCloseRequest(
    val date: LocalDate,
    @field:NotBlank
    val note: String,
)

/** A signed piece's scan, loaded for download. */
class SignedPieceFile(
    val fileName: String,
    val contentType: String,
    val bytes: ByteArray,
)
