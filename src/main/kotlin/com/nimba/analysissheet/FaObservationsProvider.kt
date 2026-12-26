package com.nimba.analysissheet

import java.time.Instant
import java.util.UUID

/** Who made an observation on the dossier. */
enum class FaObservationSource { DCM, COMITE }

/**
 * One observation the DCM (returning the dossier for corrections) or the comité
 * (returning it for completion) recorded on a dossier — each non-blank line of
 * their comment. [id] is stable across reads (the workflow event and the line),
 * so the analyst's answer stays attached to its observation; [resolved] is true
 * once the DRI resubmitted the dossier after it.
 */
data class FaObservation(
    val id: String,
    val source: FaObservationSource,
    val observation: String,
    val occurredAt: Instant,
    val resolved: Boolean,
)

/**
 * Supplies the DCM and comité observations for a dossier. Declared here and
 * implemented by the workflow module — the workflow already depends on this
 * module (publish gate, reopen on return), so the FA reads the loop through
 * this inverted interface instead of creating a module cycle.
 */
interface FaObservationsProvider {
    fun observationsFor(creditCaseId: UUID): List<FaObservation>
}
