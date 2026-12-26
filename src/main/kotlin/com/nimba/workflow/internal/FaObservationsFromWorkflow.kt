package com.nimba.workflow.internal

import com.nimba.analysissheet.FaObservation
import com.nimba.analysissheet.FaObservationSource
import com.nimba.analysissheet.FaObservationsProvider
import com.nimba.identity.Department
import com.nimba.workflow.WorkflowAction
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * The workflow-side implementation of the analysissheet module's
 * [FaObservationsProvider] (dependency inversion — see that interface's KDoc):
 * each non-blank line of a DCM REQUEST_CHANGES or a comité REQUEST_COMPLETION
 * comment is one observation, resolved once a submission followed it in the
 * timeline.
 */
@Component
class FaObservationsFromWorkflow(
    private val events: WorkflowEventRepository,
) : FaObservationsProvider {
    @Transactional(readOnly = true)
    override fun observationsFor(creditCaseId: UUID): List<FaObservation> {
        val timeline = events.findByCreditCaseIdOrderByOccurredAtAsc(creditCaseId)
        return timeline
            .filter { !it.comment.isNullOrBlank() }
            .mapNotNull { event -> sourceOf(event)?.let { event to it } }
            .flatMap { (event, source) ->
                // Resolved once the DRI has resubmitted after the observation —
                // through the corrections lane or a full resubmit.
                val resolved =
                    timeline.any {
                        (it.action == WorkflowAction.SUBMIT || it.action == WorkflowAction.SUBMIT_CORRECTIONS) &&
                            it.occurredAt.isAfter(event.occurredAt)
                    }
                event.comment
                    .orEmpty()
                    .lines()
                    .map { it.trim() }
                    .withIndex()
                    .filter { it.value.isNotBlank() }
                    .map { (index, line) -> FaObservation("${event.id}:$index", source, line, event.occurredAt, resolved) }
            }
    }

    private fun sourceOf(event: WorkflowEvent): FaObservationSource? =
        when {
            event.action == WorkflowAction.REQUEST_COMPLETION -> FaObservationSource.COMITE
            event.action == WorkflowAction.REQUEST_CHANGES && event.actorDepartment == Department.DCM -> FaObservationSource.DCM
            else -> null
        }
}
