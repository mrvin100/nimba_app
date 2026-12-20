package com.nimba.guarantee.internal

import com.nimba.shared.ObjectStore
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * Stores and retrieves guarantee attachments: one object per file under
 * `guarantees/{guaranteeId}/{attachmentId}-{fileName}`.
 */
@Component
class GuaranteeAttachmentStorage(
    private val store: ObjectStore,
) {
    fun upload(
        guaranteeId: UUID,
        attachmentId: UUID,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
    ): String {
        val key = keyFor(guaranteeId, attachmentId, fileName)
        store.put(key, contentType, bytes)
        return key
    }

    fun load(key: String): ByteArray = store.get(key).bytes

    fun delete(key: String) = store.delete(key)

    private fun keyFor(
        guaranteeId: UUID,
        attachmentId: UUID,
        fileName: String,
    ) = "guarantees/$guaranteeId/$attachmentId-${fileName.sanitize()}"

    // Object keys must not carry path separators or other characters a client could
    // use to escape the owner's own storage prefix.
    private fun String.sanitize(): String = replace(Regex("[^A-Za-z0-9._-]"), "_")
}
