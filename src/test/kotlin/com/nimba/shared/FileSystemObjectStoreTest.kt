package com.nimba.shared

import com.nimba.shared.storage.FileSystemObjectStore
import com.nimba.shared.storage.StorageSettings
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class FileSystemObjectStoreTest {
    @TempDir
    lateinit var root: Path

    private fun store() = FileSystemObjectStore(StorageSettings(backend = "filesystem", root = root.toString()))

    @Test
    fun `keeps the bytes and the content type, overwrites, then deletes`() {
        val store = store()
        store.put("avatars/42", "image/png", byteArrayOf(1, 2, 3))
        assertContentEquals(byteArrayOf(1, 2, 3), store.get("avatars/42").bytes)
        assertEquals("image/png", store.get("avatars/42").contentType)

        store.put("avatars/42", "image/jpeg", byteArrayOf(9))
        assertContentEquals(byteArrayOf(9), store.get("avatars/42").bytes)
        assertEquals("image/jpeg", store.get("avatars/42").contentType)

        store.delete("avatars/42")
        assertThrows<NoSuchFileException> { store.get("avatars/42") }
    }

    @Test
    fun `refuses keys that would leave the storage folder`() {
        val store = store()
        assertThrows<IllegalArgumentException> { store.put("../outside", "text/plain", byteArrayOf(1)) }
        assertThrows<IllegalArgumentException> { store.get("guarantees/../../etc/passwd") }
        assertThrows<IllegalArgumentException> { store.put("", "text/plain", byteArrayOf(1)) }
    }
}
