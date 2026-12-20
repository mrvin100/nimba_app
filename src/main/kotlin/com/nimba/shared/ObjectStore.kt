package com.nimba.shared

/** A stored file with the content type it was saved with. */
class StoredObject(
    val bytes: ByteArray,
    val contentType: String,
)

/**
 * Where uploaded files live (avatars, logo, FA figures, guarantee attachments).
 * Two backends share this contract, chosen by `nimba.storage.backend`:
 * `minio` (an S3-compatible service, the default for the server deployment) and
 * `filesystem` (a folder on the machine's own disk, for the single-laptop
 * desktop server where no MinIO runs).
 */
interface ObjectStore {
    fun put(
        key: String,
        contentType: String,
        bytes: ByteArray,
    )

    fun get(key: String): StoredObject

    fun delete(key: String)
}
