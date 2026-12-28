package com.nimba.workflow.internal

import com.nimba.amortizationschedule.AmortizationScheduleModuleApi
import com.nimba.analysissheet.AnalysisSheetModuleApi
import com.nimba.analysissheet.AnalysisSheetStatus
import com.nimba.creditcase.CreditCaseModuleApi
import com.nimba.creditcase.getOrThrow
import com.nimba.guarantee.GuaranteeModuleApi
import com.nimba.identity.Department
import com.nimba.identity.IdentityModuleApi
import com.nimba.notification.NotificationModuleApi
import com.nimba.workflow.WorkflowAction
import com.nimba.workflow.WorkflowStatus
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * The dossier lifecycle state machine (design §3). It is the ONLY writer of workflow
 * state: a transition validates the dossier's current status, the caller's direction
 * and any preconditions (a complete dossier to submit or to send to the comité, two
 * distinct comité approvals), then records an immutable [WorkflowEvent]. Any return
 * to the DRI clears the comité approvals and reopens the FA, so a changed dossier
 * re-earns the full review chain.
 *
 * The DCM and DRC reviews have a single way in: the verdict given when the reviewer
 * ends their review of the FA (review module, through [act]). The HTTP endpoint goes
 * through [actFromEndpoint], which refuses those two stages.
 */
@Service
class WorkflowService(
    private val workflows: CaseWorkflowRepository,
    private val events: WorkflowEventRepository,
    private val creditCases: CreditCaseModuleApi,
    private val analysisSheets: AnalysisSheetModuleApi,
    private val identity: IdentityModuleApi,
    private val notifications: NotificationModuleApi,
    private val schedules: AmortizationScheduleModuleApi,
    private val guarantees: GuaranteeModuleApi,
) {
    private companion object {
        const val COMITE_APPROVALS_REQUIRED = 2
        const val REVIEW_VERDICT_HINT =
            "Rendez votre verdict depuis la fiche d'analyse, avec « Terminer la revue »."
        val REVIEW_STAGES = setOf(WorkflowStatus.EN_REVUE_DCM, WorkflowStatus.EN_REVUE_DRC)
        val DRI_EDITING_STATUSES =
            setOf(WorkflowStatus.BROUILLON, WorkflowStatus.CORRECTIONS_DRI, WorkflowStatus.A_COMPLETER)

        /** Statuses whose next step needs a complete dossier: the DRI's submission and the envoi comité. */
        val COMPLETENESS_GATED = DRI_EDITING_STATUSES + WorkflowStatus.EN_VERIFICATION_DCM

        /**
         * After the comité: the PV, the signed pieces, the mise en place and the
         * closing. These steps are driven from the follow-up surface (which checks
         * the PV, the pieces and the FMP), never from the workflow endpoint.
         */
        val FOLLOW_UP_STAGES =
            setOf(WorkflowStatus.APPROUVE, WorkflowStatus.EN_SIGNATURE, WorkflowStatus.SIGNE, WorkflowStatus.EN_COURS)
        const val FOLLOW_UP_HINT = "Cette étape se fait depuis l'onglet « Après comité » du dossier."
    }

    @Transactional
    fun initialize(creditCaseId: UUID) {
        if (!workflows.existsByCreditCaseId(creditCaseId)) {
            workflows.save(CaseWorkflow(creditCaseId))
        }
    }

    @Transactional
    fun purge(creditCaseId: UUID) {
        events.deleteByCreditCaseId(creditCaseId)
        workflows.deleteByCreditCaseId(creditCaseId)
    }

    @Transactional(readOnly = true)
    fun state(
        creditCaseId: UUID,
        callerId: UUID,
    ): WorkflowStateResponse {
        val workflow = requireWorkflow(creditCaseId)
        return workflow.toState(callerId, identity.departmentsOf(callerId))
    }

    /**
     * The HTTP entry point. Same as [act], except that the DCM and DRC review stages
     * are refused: their verdict is given from the FA review, so a dossier is never
     * approved without the reviewer going through the sheet.
     */
    @Transactional
    fun actFromEndpoint(
        creditCaseId: UUID,
        callerId: UUID,
        action: WorkflowAction,
        comment: String?,
    ): WorkflowStateResponse {
        val status = requireWorkflow(creditCaseId).status
        if (status in REVIEW_STAGES) {
            if (reviewDepartment(status) !in identity.departmentsOf(callerId)) {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "Vous n'appartenez pas à la direction en charge de cette étape")
            }
            throw conflict(REVIEW_VERDICT_HINT)
        }
        if (status in FOLLOW_UP_STAGES) throw conflict(FOLLOW_UP_HINT)
        return act(creditCaseId, callerId, action, comment)
    }

    /**
     * What is still missing before the dossier can be submitted or sent to the
     * comité, in the words the screens show. Empty when the dossier is complete.
     */
    @Transactional(readOnly = true)
    fun missingItems(creditCaseId: UUID): List<String> =
        buildList {
            if (!schedules.hasScheduleForCase(creditCaseId)) add("le tableau d'amortissement importé")
            if (creditCases.findById(creditCaseId)?.conditionsDeBanque?.tauxInteretPct == null) {
                add("le taux d'intérêt dans les conditions de banque")
            }
            if (guarantees.listByCase(creditCaseId).isEmpty()) add("au moins une garantie")
            if (analysisSheets.findByCase(creditCaseId)?.status != AnalysisSheetStatus.PUBLISHED) {
                add("la fiche d'analyse publiée")
            }
        }

    @Transactional
    fun act(
        creditCaseId: UUID,
        callerId: UUID,
        action: WorkflowAction,
        comment: String?,
    ): WorkflowStateResponse {
        val workflow = requireWorkflow(creditCaseId)
        val actingDepartment =
            reviewDepartment(workflow.status)
                ?: throw conflict("Aucune action de revue n'est disponible à ce stade du dossier")
        if (actingDepartment !in identity.departmentsOf(callerId)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Vous n'appartenez pas à la direction en charge de cette étape")
        }
        if (action !in allowedActions(workflow.status)) {
            throw conflict("Cette action n'est pas permise à ce stade du dossier")
        }
        if (action.requiresComment && comment.isNullOrBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Un commentaire est requis pour cette action")
        }

        val from = workflow.status
        val to = apply(workflow, callerId, action)
        workflow.status = to
        workflow.updatedAt = Instant.now()
        events.save(
            WorkflowEvent(
                creditCaseId = creditCaseId,
                actorId = callerId,
                actorDepartment = actingDepartment,
                action = action,
                fromStatus = from,
                toStatus = to,
                comment = comment?.takeIf { it.isNotBlank() },
            ),
        )
        if (to != from) {
            val caseNumber = creditCases.findById(creditCaseId)?.caseNumber ?: creditCaseId.toString()
            notifyNextActor(creditCaseId, caseNumber, from, to)
        }
        return workflow.toState(callerId, identity.departmentsOf(callerId))
    }

    /** Tells whoever must act next that the dossier is waiting on them (design §12.1). */
    private fun notifyNextActor(
        creditCaseId: UUID,
        caseNumber: String,
        from: WorkflowStatus,
        to: WorkflowStatus,
    ) {
        when (to) {
            WorkflowStatus.EN_REVUE_DCM ->
                notifications.notifyDepartment(Department.DCM, creditCaseId, "Dossier $caseNumber soumis pour revue")
            WorkflowStatus.EN_REVUE_DRC ->
                notifications.notifyDepartment(Department.DRC, creditCaseId, "Dossier $caseNumber approuvé par la DCM, à votre analyse")
            WorkflowStatus.CORRECTIONS_DRI -> {
                notifications.notifyDepartment(Department.DRI, creditCaseId, "Dossier $caseNumber : observations à traiter")
                notifications.notifyDepartment(
                    Department.DCM,
                    creditCaseId,
                    "Dossier $caseNumber : copie des observations transmises au DRI",
                )
            }
            WorkflowStatus.A_COMPLETER -> {
                notifications.notifyDepartment(
                    Department.DRI,
                    creditCaseId,
                    "Dossier $caseNumber à compléter selon les observations du comité",
                )
                notifications.notifyDepartment(Department.DCM, creditCaseId, "Dossier $caseNumber renvoyé par le comité pour complément")
            }
            WorkflowStatus.EN_VERIFICATION_DCM ->
                notifications.notifyDepartment(Department.DCM, creditCaseId, "Dossier $caseNumber à vérifier avant envoi au comité")
            WorkflowStatus.PRET_POUR_COMITE ->
                notifications.notifyDepartment(Department.COMITE, creditCaseId, "Dossier $caseNumber prêt pour le comité")
            WorkflowStatus.APPROUVE -> {
                notifications.notifyDepartment(Department.DCM, creditCaseId, "Dossier $caseNumber approuvé par le comité")
                notifications.notifyDepartment(Department.DRI, creditCaseId, "Dossier $caseNumber approuvé par le comité")
            }
            WorkflowStatus.EN_ARCHIVAGE ->
                notifications.notifyDepartment(
                    Department.DCM,
                    creditCaseId,
                    "Dossier $caseNumber rejeté par le comité, archivage à finaliser",
                )
            WorkflowStatus.REJETE -> {
                notifications.notifyDepartment(Department.DRI, creditCaseId, "Dossier $caseNumber archivé après rejet du comité")
                notifications.notifyDepartment(Department.DCM, creditCaseId, "Dossier $caseNumber archivé")
            }
            WorkflowStatus.BROUILLON ->
                notifications.notifyDepartment(Department.DRI, creditCaseId, "Dossier $caseNumber renvoyé pour modifications")
            WorkflowStatus.EN_SIGNATURE ->
                notifications.notifyDepartment(
                    Department.DRI,
                    creditCaseId,
                    if (from == WorkflowStatus.SIGNE) {
                        "Dossier $caseNumber : pièces signées à reprendre selon la DCM"
                    } else {
                        "Dossier $caseNumber : PV finalisé, pièces signées à recueillir auprès du client"
                    },
                )
            WorkflowStatus.SIGNE ->
                notifications.notifyDepartment(Department.DCM, creditCaseId, "Dossier $caseNumber : pièces signées à vérifier")
            WorkflowStatus.EN_COURS ->
                notifications.notifyDepartment(Department.DRI, creditCaseId, "Dossier $caseNumber mis en place")
            WorkflowStatus.CLOTURE -> {
                notifications.notifyDepartment(Department.DRI, creditCaseId, "Dossier $caseNumber clôturé")
                notifications.notifyDepartment(Department.DCM, creditCaseId, "Dossier $caseNumber clôturé")
            }
            else -> {}
        }
    }

    @Transactional(readOnly = true)
    fun queueFor(callerId: UUID): List<QueueItemResponse> {
        val departments = identity.departmentsOf(callerId)
        return departments
            .flatMap { reviewedStatuses(it) }
            .distinct()
            .flatMap { status -> workflows.findByStatus(status) }
            // A comité member's queue excludes dossiers they have already voted on.
            .filterNot { it.status == WorkflowStatus.PRET_POUR_COMITE && callerId in it.comiteApprovers }
            .mapNotNull { workflow ->
                creditCases.findById(workflow.creditCaseId)?.let { case ->
                    QueueItemResponse(
                        creditCaseId = workflow.creditCaseId,
                        caseNumber = case.caseNumber,
                        clientId = case.clientId,
                        clientName = case.clientName,
                        productType = case.productType,
                        contractType = case.contractType,
                        status = workflow.status,
                        createdAt = case.createdAt,
                        updatedAt = workflow.updatedAt,
                    )
                }
            }.sortedBy { it.updatedAt }
    }

    @Transactional(readOnly = true)
    fun statuses(creditCaseIds: List<UUID>): List<CaseWorkflowStatusResponse> =
        creditCaseIds
            .mapNotNull { id -> workflows.findByCreditCaseId(id) }
            .map { CaseWorkflowStatusResponse(it.creditCaseId, it.status) }

    /** Dossier counts per lifecycle status, admin dashboard funnel. */
    @Transactional(readOnly = true)
    fun statusCounts(): Map<WorkflowStatus, Long> = WorkflowStatus.entries.associateWith { workflows.countByStatus(it) }

    /** How many dossiers are currently awaiting action from each direction (same ownership as the queues). */
    @Transactional(readOnly = true)
    fun pendingCountByDepartment(): Map<Department, Long> =
        Department.entries.associateWith { department ->
            reviewedStatuses(department).sumOf { workflows.countByStatus(it) }
        }

    /**
     * Average time (hours) a dossier spends in each status before moving on, derived
     * from the event journal (plus the workflow's own [CaseWorkflow.createdAt] for the
     * time spent in the initial BROUILLON before the first transition). A status with
     * no completed transition yet (including one no dossier has ever left) is absent
     * from the result — still-open time isn't a "duration" yet.
     */
    @Transactional(readOnly = true)
    fun averageHoursInStatus(): Map<WorkflowStatus, Double> {
        val eventsByCase = events.findAll().groupBy { it.creditCaseId }
        val hoursByStatus = mutableMapOf<WorkflowStatus, MutableList<Double>>()
        for (workflow in workflows.findAll()) {
            var previousStatus = WorkflowStatus.BROUILLON
            var previousTime = workflow.createdAt
            for (event in eventsByCase[workflow.creditCaseId].orEmpty().sortedBy { it.occurredAt }) {
                val hours = Duration.between(previousTime, event.occurredAt).toMinutes() / 60.0
                hoursByStatus.getOrPut(previousStatus) { mutableListOf() }.add(hours)
                previousStatus = event.toStatus
                previousTime = event.occurredAt
            }
        }
        return hoursByStatus.mapValues { (_, hours) -> hours.average() }
    }

    /** Applies the action's side effects and returns the resulting status (design §12.1). */
    private fun apply(
        workflow: CaseWorkflow,
        callerId: UUID,
        action: WorkflowAction,
    ): WorkflowStatus =
        when (action) {
            WorkflowAction.SUBMIT -> {
                requireComplete(workflow.creditCaseId)
                WorkflowStatus.EN_REVUE_DCM
            }

            WorkflowAction.SUBMIT_CORRECTIONS -> {
                requireComplete(workflow.creditCaseId)
                WorkflowStatus.EN_VERIFICATION_DCM
            }

            WorkflowAction.APPROVE ->
                when (workflow.status) {
                    WorkflowStatus.EN_REVUE_DCM -> WorkflowStatus.EN_REVUE_DRC
                    // DRC's avis favorable: straight to the DCM verification —
                    // the DRC analyses the dossier only once.
                    WorkflowStatus.EN_REVUE_DRC -> WorkflowStatus.EN_VERIFICATION_DCM
                    WorkflowStatus.PRET_POUR_COMITE -> {
                        if (callerId in workflow.comiteApprovers) {
                            throw conflict("Vous avez déjà approuvé ce dossier")
                        }
                        workflow.comiteApprovers.add(callerId)
                        if (workflow.comiteApprovers.size >= COMITE_APPROVALS_REQUIRED) {
                            WorkflowStatus.APPROUVE
                        } else {
                            WorkflowStatus.PRET_POUR_COMITE
                        }
                    }
                    else -> throw conflict("Cette action n'est pas permise à ce stade du dossier")
                }

            WorkflowAction.REQUEST_CHANGES ->
                when (workflow.status) {
                    // A signed piece to redo: back to the collection, the FA stays as approved.
                    WorkflowStatus.SIGNE -> WorkflowStatus.EN_SIGNATURE
                    // The DCM review loop restarts the dossier from the draft.
                    WorkflowStatus.EN_REVUE_DCM -> returnToDri(workflow, WorkflowStatus.BROUILLON)
                    // DRC observations (and a DCM verification bounce) stay in
                    // the post-DRC lane: the DRI corrects, the DCM verifies.
                    WorkflowStatus.EN_REVUE_DRC, WorkflowStatus.EN_VERIFICATION_DCM ->
                        returnToDri(workflow, WorkflowStatus.CORRECTIONS_DRI)
                    else -> throw conflict("Cette action n'est pas permise à ce stade du dossier")
                }

            WorkflowAction.REQUEST_COMPLETION -> returnToDri(workflow, WorkflowStatus.A_COMPLETER)

            WorkflowAction.SEND_TO_COMITE -> {
                requireComplete(workflow.creditCaseId)
                WorkflowStatus.PRET_POUR_COMITE
            }

            WorkflowAction.REJECT -> {
                // The comité's rejection sends the dossier to the DCM, who
                // records the final archiving note (explicit ARCHIVE step).
                workflow.comiteApprovers.clear()
                WorkflowStatus.EN_ARCHIVAGE
            }

            WorkflowAction.ARCHIVE -> {
                creditCases.archive(workflow.creditCaseId)
                WorkflowStatus.REJETE
            }

            // The follow-up module checks each step's preconditions (final PV,
            // every piece scanned, FMP generated) before calling.
            WorkflowAction.OPEN_SIGNATURE -> WorkflowStatus.EN_SIGNATURE
            WorkflowAction.DECLARE_SIGNED -> WorkflowStatus.SIGNE
            WorkflowAction.CONFIRM_SETUP -> WorkflowStatus.EN_COURS
            WorkflowAction.CLOSE -> WorkflowStatus.CLOTURE
        }

    private fun requireComplete(creditCaseId: UUID) {
        val missing = missingItems(creditCaseId)
        if (missing.isNotEmpty()) {
            throw conflict("Le dossier est incomplet. Il manque ${missing.joinToString(", ")}.")
        }
    }

    /** Any return to a DRI-owned status clears the comité votes and reopens the FA for editing. */
    private fun returnToDri(
        workflow: CaseWorkflow,
        to: WorkflowStatus,
    ): WorkflowStatus {
        workflow.comiteApprovers.clear()
        analysisSheets.reopen(workflow.creditCaseId)
        return to
    }

    private fun requireWorkflow(creditCaseId: UUID): CaseWorkflow {
        // Surfaces the case's canonical 404 when the dossier itself is unknown.
        creditCases.getOrThrow(creditCaseId)
        return workflows.findByCreditCaseId(creditCaseId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun workflow pour ce dossier")
    }

    private fun CaseWorkflow.toState(
        callerId: UUID,
        callerDepartments: Set<Department>,
    ): WorkflowStateResponse {
        val timeline =
            events.findByCreditCaseIdOrderByOccurredAtAsc(creditCaseId).map { event ->
                WorkflowEventResponse(
                    id = requireNotNull(event.id),
                    actorId = event.actorId,
                    actorName = identity.findUser(event.actorId)?.fullName ?: "—",
                    actorDepartment = event.actorDepartment,
                    action = event.action,
                    fromStatus = event.fromStatus,
                    toStatus = event.toStatus,
                    comment = event.comment,
                    occurredAt = event.occurredAt,
                )
            }
        val expected = reviewDepartment(status)
        val actionable = expected != null && expected in callerDepartments
        val missing = if (status in COMPLETENESS_GATED) missingItems(creditCaseId) else emptyList()
        val available = if (actionable) availableActions(callerId, missing.isEmpty()) else emptyList()
        val hint =
            when {
                !actionable -> null
                status in REVIEW_STAGES -> REVIEW_VERDICT_HINT
                status in FOLLOW_UP_STAGES -> FOLLOW_UP_HINT
                missing.isEmpty() -> null
                status == WorkflowStatus.EN_VERIFICATION_DCM ->
                    "Avant l'envoi au comité, il manque ${missing.joinToString(", ")}."
                else -> "Avant de soumettre le dossier, il manque ${missing.joinToString(", ")}."
            }
        return WorkflowStateResponse(
            creditCaseId = creditCaseId,
            status = status,
            availableActions = available,
            comiteApprovals = comiteApprovers.size,
            comiteApprovalsRequired = COMITE_APPROVALS_REQUIRED,
            hint = hint,
            missingItems = missing,
            timeline = timeline,
        )
    }

    private fun CaseWorkflow.availableActions(
        callerId: UUID,
        complete: Boolean,
    ): List<WorkflowAction> =
        when (status) {
            WorkflowStatus.BROUILLON -> if (complete) listOf(WorkflowAction.SUBMIT) else emptyList()
            WorkflowStatus.CORRECTIONS_DRI, WorkflowStatus.A_COMPLETER ->
                if (complete) listOf(WorkflowAction.SUBMIT_CORRECTIONS) else emptyList()
            // The verdict is given from the FA review ("Terminer la revue"), never from here.
            WorkflowStatus.EN_REVUE_DCM, WorkflowStatus.EN_REVUE_DRC -> emptyList()
            WorkflowStatus.EN_VERIFICATION_DCM ->
                if (complete) {
                    listOf(WorkflowAction.SEND_TO_COMITE, WorkflowAction.REQUEST_CHANGES)
                } else {
                    listOf(WorkflowAction.REQUEST_CHANGES)
                }
            WorkflowStatus.PRET_POUR_COMITE ->
                if (callerId in comiteApprovers) {
                    emptyList()
                } else {
                    listOf(WorkflowAction.APPROVE, WorkflowAction.REQUEST_COMPLETION, WorkflowAction.REJECT)
                }
            WorkflowStatus.EN_ARCHIVAGE -> listOf(WorkflowAction.ARCHIVE)
            else -> emptyList()
        }

    private fun allowedActions(status: WorkflowStatus): Set<WorkflowAction> =
        when (status) {
            WorkflowStatus.BROUILLON -> setOf(WorkflowAction.SUBMIT)
            WorkflowStatus.CORRECTIONS_DRI, WorkflowStatus.A_COMPLETER -> setOf(WorkflowAction.SUBMIT_CORRECTIONS)
            WorkflowStatus.EN_REVUE_DCM, WorkflowStatus.EN_REVUE_DRC ->
                setOf(WorkflowAction.APPROVE, WorkflowAction.REQUEST_CHANGES)
            WorkflowStatus.EN_VERIFICATION_DCM -> setOf(WorkflowAction.SEND_TO_COMITE, WorkflowAction.REQUEST_CHANGES)
            WorkflowStatus.PRET_POUR_COMITE ->
                setOf(WorkflowAction.APPROVE, WorkflowAction.REQUEST_COMPLETION, WorkflowAction.REJECT)
            WorkflowStatus.EN_ARCHIVAGE -> setOf(WorkflowAction.ARCHIVE)
            WorkflowStatus.APPROUVE -> setOf(WorkflowAction.OPEN_SIGNATURE)
            WorkflowStatus.EN_SIGNATURE -> setOf(WorkflowAction.DECLARE_SIGNED)
            WorkflowStatus.SIGNE -> setOf(WorkflowAction.CONFIRM_SETUP, WorkflowAction.REQUEST_CHANGES)
            WorkflowStatus.EN_COURS -> setOf(WorkflowAction.CLOSE)
            else -> emptySet()
        }

    /** The direction whose turn it is to act at a given status, or null at a terminal state. */
    private fun reviewDepartment(status: WorkflowStatus): Department? =
        when (status) {
            WorkflowStatus.BROUILLON, WorkflowStatus.CORRECTIONS_DRI, WorkflowStatus.A_COMPLETER,
            WorkflowStatus.EN_SIGNATURE,
            -> Department.DRI
            WorkflowStatus.EN_REVUE_DCM, WorkflowStatus.EN_VERIFICATION_DCM, WorkflowStatus.EN_ARCHIVAGE,
            WorkflowStatus.APPROUVE, WorkflowStatus.SIGNE, WorkflowStatus.EN_COURS,
            -> Department.DCM
            WorkflowStatus.EN_REVUE_DRC -> Department.DRC
            WorkflowStatus.PRET_POUR_COMITE -> Department.COMITE
            else -> null
        }

    /**
     * The statuses a direction has to act on (inverse of [reviewDepartment]), for the
     * queues and pending counts. EN_COURS is left out: a running repayment only waits
     * for its closing, so it would sit in the DCM queue for months.
     */
    private fun reviewedStatuses(department: Department): List<WorkflowStatus> =
        when (department) {
            Department.DRI ->
                listOf(WorkflowStatus.BROUILLON, WorkflowStatus.CORRECTIONS_DRI, WorkflowStatus.A_COMPLETER, WorkflowStatus.EN_SIGNATURE)
            Department.DCM ->
                listOf(
                    WorkflowStatus.EN_REVUE_DCM,
                    WorkflowStatus.EN_VERIFICATION_DCM,
                    WorkflowStatus.EN_ARCHIVAGE,
                    WorkflowStatus.APPROUVE,
                    WorkflowStatus.SIGNE,
                )
            Department.DRC -> listOf(WorkflowStatus.EN_REVUE_DRC)
            Department.COMITE -> listOf(WorkflowStatus.PRET_POUR_COMITE)
        }

    private fun conflict(message: String) = ResponseStatusException(HttpStatus.CONFLICT, message)

    private val WorkflowAction.requiresComment: Boolean
        get() =
            this in
                setOf(
                    WorkflowAction.REQUEST_CHANGES,
                    WorkflowAction.REQUEST_COMPLETION,
                    WorkflowAction.REJECT,
                    WorkflowAction.ARCHIVE,
                    WorkflowAction.CLOSE,
                )
}
