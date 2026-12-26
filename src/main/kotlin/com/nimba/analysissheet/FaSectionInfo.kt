package com.nimba.analysissheet

import java.time.Instant

/**
 * One section of a case's FA, resolved for display: its registry metadata plus
 * whatever content was stored for it. [contentJson] and [updatedAt] stay null
 * for COMPUTED and BOUND sections (never persisted — see [FaSectionType]) and
 * for an editable section nothing has been saved to yet. [defaultContentJson]
 * carries the prefill for sections that start populated instead of empty
 * (see [FaSectionDefaults]) — the editor seeds from it, the export prints it
 * when [contentJson] is null.
 */
data class FaSectionInfo(
    val key: FaSectionKey,
    val pilier: FaPilier,
    val type: FaSectionType,
    val label: String,
    val contentJson: String? = null,
    val updatedAt: Instant? = null,
    val defaultContentJson: String? = null,
    /** Uploaded figures, IMAGE-type sections only — always empty for the others. */
    val images: List<FaSectionImageInfo> = emptyList(),
    /** Filled only when the dossier needs it; left empty, the export leaves it out. */
    val optional: Boolean = key in FaSectionRegistry.OPTIONAL,
)
