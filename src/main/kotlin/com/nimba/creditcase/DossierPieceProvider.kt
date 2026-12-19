package com.nimba.creditcase

import java.util.UUID

/**
 * One piece of a dossier as the bordereau lists it: what it is, where it stands
 * and the files that go into the dossier ZIP (none when the piece is missing or
 * has no document of its own).
 */
data class DossierPiece(
    /** Position on the bordereau (lower first). */
    val order: Int,
    val label: String,
    /** Where the piece stands, in the words the bordereau prints ("Publiée", "Absente"...). */
    val status: String,
    /** Whether the piece is complete; a missing or draft piece is flagged on the bordereau. */
    val complete: Boolean,
    val files: List<DossierFile> = emptyList(),
)

/** A file of a [DossierPiece]; [path] is its place inside the ZIP (folders allowed). */
class DossierFile(
    val path: String,
    val content: ByteArray,
)

/**
 * Contributes the pieces a module holds to the dossier export. Declared here and
 * implemented by the modules that already depend on this one (FA, TA and
 * traités, guarantees, PV, FMP, workflow), so the credit-case module assembles
 * the ZIP without knowing any of them.
 */
interface DossierPieceProvider {
    fun pieces(creditCaseId: UUID): List<DossierPiece>
}
