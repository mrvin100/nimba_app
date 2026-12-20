package com.nimba.analysissheet.internal

import com.nimba.shared.ObjectStore
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * Stores and retrieves FA section figures: one object per image under
 * `analysis-sheets/{sheetId}/{imageId}-{fileName}`.
 */
@Component
class AnalysisSheetImageStorage(
    private val store: ObjectStore,
) {
    fun upload(
        sheetId: UUID,
        imageId: UUID,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
    ): String {
        val key = keyFor(sheetId, imageId, fileName)
        store.put(key, contentType, bytes)
        return key
    }

    fun load(key: String): ByteArray = store.get(key).bytes

    fun delete(key: String) = store.delete(key)

    private fun keyFor(
        sheetId: UUID,
        imageId: UUID,
        fileName: String,
    ) = "analysis-sheets/$sheetId/$imageId-${fileName.sanitize()}"

    // Object keys must not carry path separators or other characters a client could
    // use to escape the owner's own storage prefix.
    private fun String.sanitize(): String = replace(Regex("[^A-Za-z0-9._-]"), "_")
}
