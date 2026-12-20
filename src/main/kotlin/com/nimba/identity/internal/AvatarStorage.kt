package com.nimba.identity.internal

import com.nimba.shared.ObjectStore
import org.springframework.stereotype.Component
import java.util.UUID

/** An avatar image loaded from storage, with its content type for serving. */
data class AvatarObject(
    val bytes: ByteArray,
    val contentType: String,
)

/** Stores and retrieves user avatars: one object per user (overwritten on re-upload) under `avatars/{userId}`. */
@Component
class AvatarStorage(
    private val store: ObjectStore,
) {
    fun upload(
        userId: UUID,
        contentType: String,
        bytes: ByteArray,
    ): String {
        val key = keyFor(userId)
        store.put(key, contentType, bytes)
        return key
    }

    fun load(key: String): AvatarObject = store.get(key).let { AvatarObject(it.bytes, it.contentType) }

    fun delete(key: String) = store.delete(key)

    private fun keyFor(userId: UUID) = "avatars/$userId"
}
