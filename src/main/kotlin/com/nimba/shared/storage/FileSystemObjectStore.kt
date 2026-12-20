package com.nimba.shared.storage

import com.nimba.shared.ObjectStore
import com.nimba.shared.StoredObject
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Root folder of the file-system object store. */
@ConfigurationProperties("nimba.storage")
data class StorageSettings(
    val backend: String = "minio",
    val root: String = "storage/objects",
)

/**
 * Files in a folder on the machine's disk, for the single-laptop desktop server.
 * Each object is a file named after its key, with its content type in a small
 * `.type` file beside it. Keys never leave the root: a key that would (`..`,
 * absolute path) is refused. Writes go through a temporary file then a move, so
 * a crash never leaves half a file behind.
 */
@Component
@ConditionalOnProperty(name = ["nimba.storage.backend"], havingValue = "filesystem")
class FileSystemObjectStore(
    settings: StorageSettings,
) : ObjectStore {
    private val root: Path = Path.of(settings.root).toAbsolutePath().normalize()

    override fun put(
        key: String,
        contentType: String,
        bytes: ByteArray,
    ) {
        val file = resolve(key)
        Files.createDirectories(file.parent)
        val temporary = Files.createTempFile(file.parent, ".upload-", ".tmp")
        Files.write(temporary, bytes)
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        Files.writeString(typeFile(file), contentType)
    }

    override fun get(key: String): StoredObject {
        val file = resolve(key)
        if (!Files.isRegularFile(file)) throw NoSuchFileException(key)
        val type = typeFile(file).takeIf { Files.isRegularFile(it) }?.let { Files.readString(it).trim() }
        return StoredObject(Files.readAllBytes(file), type?.ifBlank { null } ?: DEFAULT_CONTENT_TYPE)
    }

    override fun delete(key: String) {
        val file = resolve(key)
        Files.deleteIfExists(file)
        Files.deleteIfExists(typeFile(file))
    }

    private fun resolve(key: String): Path {
        val file = root.resolve(key).normalize()
        require(key.isNotBlank() && file.startsWith(root) && file != root) { "Clé de stockage invalide" }
        return file
    }

    private fun typeFile(file: Path): Path = file.resolveSibling("${file.fileName}.type")
}
