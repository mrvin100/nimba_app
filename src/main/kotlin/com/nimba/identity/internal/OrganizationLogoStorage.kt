package com.nimba.identity.internal

import com.nimba.shared.ObjectStore
import org.springframework.stereotype.Component

/**
 * Stores and retrieves the organisation logo. There is a single logo for the whole
 * (mono-tenant) organisation, so it lives under one fixed key, overwritten on
 * re-upload. The content type is kept on the settings row, so reads return only the
 * bytes.
 */
@Component
class OrganizationLogoStorage(
    private val store: ObjectStore,
) {
    fun upload(
        contentType: String,
        bytes: ByteArray,
    ): String {
        store.put(KEY, contentType, bytes)
        return KEY
    }

    fun load(key: String): ByteArray = store.get(key).bytes

    fun delete(key: String) = store.delete(key)

    private companion object {
        const val KEY = "branding/organization-logo"
    }
}
