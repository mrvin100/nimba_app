package com.nimba.followup.internal

import com.nimba.shared.ObjectStore
import org.springframework.stereotype.Component
import java.util.UUID

/** Stores the scans of the signed pieces: one object per piece under `followup/{caseId}/{pieceId}-{fileName}`. */
@Component
class SignedPieceStorage(
    private val store: ObjectStore,
) {
    fun upload(
        creditCaseId: UUID,
        pieceId: UUID,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
    ): String {
        val key = "followup/$creditCaseId/$pieceId-${fileName.sanitize()}"
        store.put(key, contentType, bytes)
        return key
    }

    fun load(key: String): ByteArray = store.get(key).bytes

    /** Best-effort: a file left behind is harmless, a failed request over it is not. */
    fun delete(key: String) {
        runCatching { store.delete(key) }
    }

    // Object keys must not carry path separators or other characters a client could
    // use to escape the dossier's own storage prefix.
    private fun String.sanitize(): String = replace(Regex("[^A-Za-z0-9._-]"), "_")
}
