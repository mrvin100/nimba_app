package com.nimba.followup.internal

import com.nimba.amortizationschedule.AmortizationScheduleModuleApi
import com.nimba.creditcase.ContractType
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.getOrThrow
import com.nimba.fmp.FmpModuleApi
import com.nimba.guarantee.GuaranteeKind
import com.nimba.guarantee.GuaranteeModuleApi
import com.nimba.identity.Department
import com.nimba.identity.IdentityModuleApi
import com.nimba.pv.PvModuleApi
import com.nimba.pv.PvStatus
import com.nimba.workflow.WorkflowAction
import com.nimba.workflow.WorkflowModuleApi
import com.nimba.workflow.WorkflowStatus
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * The dossier's life after the comité (design §12.1, EPIC-11/12): the DRI collects
 * the client's signed pieces, the DCM checks them and confirms the mise en place,
 * then closes the dossier once repaid. Each step checks its own preconditions here
 * and moves the dossier through [WorkflowModuleApi.act], which stays the only
 * writer of the lifecycle status and journals every move.
 */
@Service
class FollowUpService(
    private val pieces: SignedPieceRepository,
    private val followUps: CaseFollowUpRepository,
    private val storage: SignedPieceStorage,
    private val workflow: WorkflowModuleApi,
    private val pvs: PvModuleApi,
    private val fmps: FmpModuleApi,
    private val guarantees: GuaranteeModuleApi,
    private val creditCases: CreditCaseModuleApi,
    private val schedules: AmortizationScheduleModuleApi,
    private val identity: IdentityModuleApi,
    private val clock: Clock,
) {
    private companion object {
        const val MAX_LABEL = 200
        val FRENCH_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    }

    @Transactional(readOnly = true)
    fun state(
        creditCaseId: UUID,
        callerId: UUID,
    ): FollowUpStateResponse {
        creditCases.getOrThrow(creditCaseId)
        val status = requireStatus(creditCaseId)
        val departments = identity.departmentsOf(callerId)
        val isDri = Department.DRI in departments
        val isDcm = Department.DCM in departments
        val pvFinal = pvs.findByCase(creditCaseId)?.status == PvStatus.FINAL
        val fmpGenerated = fmps.findByCase(creditCaseId) != null
        val list = pieces.findByCreditCaseIdOrderByPositionAsc(creditCaseId)
        val followUp = followUps.findByCreditCaseId(creditCaseId)
        val missingScans = list.filterNot { it.received }.map { it.label }
        return FollowUpStateResponse(
            creditCaseId = creditCaseId,
            status = status,
            pvFinal = pvFinal,
            fmpGenerated = fmpGenerated,
            pieces = list.map { it.toResponse() },
            missingScans = missingScans,
            canOpenSignature = isDcm && status == WorkflowStatus.APPROUVE && pvFinal,
            canEditPieces = isDri && status == WorkflowStatus.EN_SIGNATURE,
            canDeclareSigned = isDri && status == WorkflowStatus.EN_SIGNATURE && list.isNotEmpty() && missingScans.isEmpty(),
            canReview = isDcm && status == WorkflowStatus.SIGNE,
            canConfirmSetup = isDcm && status == WorkflowStatus.SIGNE && fmpGenerated,
            canClose = isDcm && status == WorkflowStatus.EN_COURS,
            miseEnPlace =
                followUp?.miseEnPlaceDate?.let {
                    FollowUpStepResponse(it, followUp.miseEnPlaceBy?.let(::nameOf), note = null)
                },
            cloture =
                followUp?.clotureDate?.let {
                    FollowUpStepResponse(it, followUp.clotureBy?.let(::nameOf), followUp.clotureNote)
                },
            repayment = if (status in setOf(WorkflowStatus.EN_COURS, WorkflowStatus.CLOTURE)) repayment(creditCaseId) else null,
        )
    }

    /**
     * Opens the collection of signed pieces: seeds the default list (once) and moves
     * the dossier to EN_SIGNATURE. Called when the PV is finalized, and by the DCM
     * for a dossier whose PV was finalized before this step existed.
     */
    @Transactional
    fun openSignature(
        creditCaseId: UUID,
        actorId: UUID,
    ) {
        if (requireStatus(creditCaseId) != WorkflowStatus.APPROUVE) {
            throw conflict("La signature ne s'ouvre que sur un dossier approuvé par le comité")
        }
        if (pvs.findByCase(creditCaseId)?.status != PvStatus.FINAL) {
            throw conflict("Finalisez le PV avant d'ouvrir la signature")
        }
        if (!pieces.existsByCreditCaseId(creditCaseId)) {
            defaultLabels(creditCaseId).forEachIndexed { index, label ->
                pieces.save(SignedPiece(creditCaseId, label, index + 1))
            }
        }
        workflow.act(creditCaseId, actorId, WorkflowAction.OPEN_SIGNATURE, null)
    }

    @Transactional
    fun addPiece(
        creditCaseId: UUID,
        label: String,
    ) {
        requireCollecting(creditCaseId)
        val position = (pieces.findByCreditCaseIdOrderByPositionAsc(creditCaseId).maxOfOrNull { it.position } ?: 0) + 1
        pieces.save(SignedPiece(creditCaseId, cleanLabel(label), position))
    }

    @Transactional
    fun renamePiece(
        creditCaseId: UUID,
        pieceId: UUID,
        label: String,
    ) {
        requireCollecting(creditCaseId)
        val piece = requirePiece(creditCaseId, pieceId)
        piece.label = cleanLabel(label)
        piece.updatedAt = Instant.now()
    }

    @Transactional
    fun deletePiece(
        creditCaseId: UUID,
        pieceId: UUID,
    ) {
        requireCollecting(creditCaseId)
        val piece = requirePiece(creditCaseId, pieceId)
        pieces.delete(piece)
        piece.storageKey?.let(storage::delete)
    }

    @Transactional
    fun attachScan(
        creditCaseId: UUID,
        pieceId: UUID,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
        uploadedBy: UUID,
    ) {
        requireCollecting(creditCaseId)
        if (bytes.isEmpty()) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Le fichier est vide")
        val piece = requirePiece(creditCaseId, pieceId)
        val previous = piece.storageKey
        val key = storage.upload(creditCaseId, pieceId, fileName, contentType, bytes)
        piece.fileName = fileName
        piece.contentType = contentType
        piece.sizeBytes = bytes.size.toLong()
        piece.storageKey = key
        piece.receivedAt = Instant.now()
        piece.receivedBy = uploadedBy
        piece.updatedAt = Instant.now()
        if (previous != null && previous != key) storage.delete(previous)
    }

    @Transactional
    fun removeScan(
        creditCaseId: UUID,
        pieceId: UUID,
    ) {
        requireCollecting(creditCaseId)
        val piece = requirePiece(creditCaseId, pieceId)
        val key = piece.storageKey ?: return
        piece.fileName = null
        piece.contentType = null
        piece.sizeBytes = null
        piece.storageKey = null
        piece.receivedAt = null
        piece.receivedBy = null
        piece.updatedAt = Instant.now()
        storage.delete(key)
    }

    @Transactional(readOnly = true)
    fun readScan(
        creditCaseId: UUID,
        pieceId: UUID,
    ): SignedPieceFile {
        val piece = requirePiece(creditCaseId, pieceId)
        val key = piece.storageKey ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun scan pour cette pièce")
        return SignedPieceFile(
            fileName = requireNotNull(piece.fileName),
            contentType = piece.contentType ?: "application/octet-stream",
            bytes = storage.load(key),
        )
    }

    /** DRI: every piece is received and scanned; the DCM can now check them. */
    @Transactional
    fun declareSigned(
        creditCaseId: UUID,
        actorId: UUID,
    ) {
        requireCollecting(creditCaseId)
        val list = pieces.findByCreditCaseIdOrderByPositionAsc(creditCaseId)
        if (list.isEmpty()) throw conflict("Ajoutez au moins une pièce signée")
        val missing = list.filterNot { it.received }.map { it.label }
        if (missing.isNotEmpty()) {
            throw conflict("Il manque le scan de : ${missing.joinToString(", ")}.")
        }
        workflow.act(creditCaseId, actorId, WorkflowAction.DECLARE_SIGNED, null)
    }

    /** DCM: a signed piece needs redoing; back to the DRI's collection. */
    @Transactional
    fun returnForCorrection(
        creditCaseId: UUID,
        actorId: UUID,
        comment: String,
    ) {
        if (requireStatus(creditCaseId) != WorkflowStatus.SIGNE) {
            throw conflict("Seul un dossier signé peut être renvoyé à la collecte des pièces")
        }
        workflow.act(creditCaseId, actorId, WorkflowAction.REQUEST_CHANGES, comment)
    }

    /** DCM: the pieces are in order and the FMP is out; the repayment starts. */
    @Transactional
    fun confirmSetup(
        creditCaseId: UUID,
        actorId: UUID,
        date: LocalDate,
    ) {
        if (requireStatus(creditCaseId) != WorkflowStatus.SIGNE) {
            throw conflict("La mise en place se confirme une fois les pièces signées déclarées")
        }
        if (fmps.findByCase(creditCaseId) == null) {
            throw conflict("Générez la fiche de mise en place avant de confirmer la mise en place")
        }
        requireNotFuture(date, "La date de mise en place")
        val followUp = followUps.findByCreditCaseId(creditCaseId) ?: followUps.save(CaseFollowUp(creditCaseId))
        followUp.miseEnPlaceDate = date
        followUp.miseEnPlaceBy = actorId
        followUp.updatedAt = Instant.now()
        workflow.act(creditCaseId, actorId, WorkflowAction.CONFIRM_SETUP, "Mise en place le ${date.format(FRENCH_DATE)}")
    }

    /** DCM: the credit is repaid; the dossier is closed with a note. */
    @Transactional
    fun close(
        creditCaseId: UUID,
        actorId: UUID,
        date: LocalDate,
        note: String,
    ) {
        if (requireStatus(creditCaseId) != WorkflowStatus.EN_COURS) {
            throw conflict("Seul un dossier en cours de remboursement peut être clôturé")
        }
        if (note.isBlank()) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Une note de clôture est requise")
        requireNotFuture(date, "La date de clôture")
        val followUp = followUps.findByCreditCaseId(creditCaseId) ?: followUps.save(CaseFollowUp(creditCaseId))
        followUp.miseEnPlaceDate?.let { setup ->
            if (date.isBefore(setup)) throw badRequest("La date de clôture ne peut pas précéder la mise en place")
        }
        followUp.clotureDate = date
        followUp.clotureBy = actorId
        followUp.clotureNote = note.trim()
        followUp.updatedAt = Instant.now()
        workflow.act(creditCaseId, actorId, WorkflowAction.CLOSE, note.trim())
    }

    @Transactional
    fun purge(creditCaseId: UUID) {
        val keys = pieces.findByCreditCaseIdOrderByPositionAsc(creditCaseId).mapNotNull { it.storageKey }
        pieces.deleteByCreditCaseId(creditCaseId)
        followUps.deleteByCreditCaseId(creditCaseId)
        keys.forEach(storage::delete)
    }

    @Transactional(readOnly = true)
    fun piecesOf(creditCaseId: UUID): List<SignedPiece> = pieces.findByCreditCaseIdOrderByPositionAsc(creditCaseId)

    fun load(key: String): ByteArray = storage.load(key)

    /** The planned échéancier from the TA, with what is already due as of today. */
    private fun repayment(creditCaseId: UUID): RepaymentResponse? {
        val lines = schedules.scheduleLines(creditCaseId)
        if (lines.isEmpty()) return null
        val today = LocalDate.now(clock)
        val rows =
            lines.map { line ->
                RepaymentLineResponse(
                    numero = line.numeroEcheance,
                    date = line.dateEcheance,
                    loyerTtc = line.loyerTtc,
                    capital = line.capital,
                    interet = line.interet,
                    capitalRestantDu = line.capitalRestantDu,
                    echue = line.dateEcheance?.let { !it.isAfter(today) } ?: false,
                )
            }
        val dated = rows.filter { it.date != null }
        val lastDue = dated.lastOrNull { it.echue }
        return RepaymentResponse(
            echeancesTotal = dated.size,
            echeancesEchues = dated.count { it.echue },
            prochaineEcheance = dated.firstOrNull { !it.echue },
            capitalRestantDu = lastDue?.capitalRestantDu ?: schedules.scheduleSummary(creditCaseId)?.loanAmount,
            lignes = rows,
        )
    }

    private fun defaultLabels(creditCaseId: UUID): List<String> {
        val case = creditCases.getOrThrow(creditCaseId)
        return buildList {
            add("Notification de financement signée « lu et approuvé » par le client")
            if (case.contractType != ContractType.SANS_CONTRAT) add("Contrat de leasing signé")
            add("Traites signées")
            guarantees
                .listByCase(creditCaseId)
                .filter { it.kind == GuaranteeKind.A_RECUEILLIR }
                .forEach { add("Garantie à recueillir : ${it.description}".take(MAX_LABEL)) }
            add("Justificatif du paiement du premier loyer")
        }
    }

    private fun SignedPiece.toResponse() =
        SignedPieceResponse(
            id = requireNotNull(id),
            label = label,
            position = position,
            received = received,
            fileName = fileName,
            contentType = contentType,
            sizeBytes = sizeBytes,
            receivedAt = receivedAt,
            receivedByName = receivedBy?.let(::nameOf),
        )

    private fun nameOf(userId: UUID): String = identity.findUser(userId)?.fullName ?: "—"

    private fun requireStatus(creditCaseId: UUID): WorkflowStatus =
        workflow.statusOf(creditCaseId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun workflow pour ce dossier")

    private fun requireCollecting(creditCaseId: UUID) {
        creditCases.getOrThrow(creditCaseId)
        if (requireStatus(creditCaseId) != WorkflowStatus.EN_SIGNATURE) {
            throw conflict("Les pièces signées se modifient pendant l'étape de signature")
        }
    }

    private fun requirePiece(
        creditCaseId: UUID,
        pieceId: UUID,
    ): SignedPiece =
        pieces
            .findById(pieceId)
            .filter { it.creditCaseId == creditCaseId }
            .orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Pièce introuvable") }

    private fun cleanLabel(label: String): String {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) throw badRequest("Le libellé de la pièce est requis")
        if (trimmed.length > MAX_LABEL) throw badRequest("Le libellé de la pièce dépasse $MAX_LABEL caractères")
        return trimmed
    }

    private fun requireNotFuture(
        date: LocalDate,
        what: String,
    ) {
        if (date.isAfter(LocalDate.now(clock))) throw badRequest("$what ne peut pas être dans le futur")
    }

    private fun conflict(message: String) = ResponseStatusException(HttpStatus.CONFLICT, message)

    private fun badRequest(message: String) = ResponseStatusException(HttpStatus.BAD_REQUEST, message)
}
