package com.nimba.shared.storage

import com.nimba.shared.ObjectStore
import com.nimba.shared.StoredObject
import io.minio.BucketExistsArgs
import io.minio.GetObjectArgs
import io.minio.MakeBucketArgs
import io.minio.MinioClient
import io.minio.PutObjectArgs
import io.minio.RemoveObjectArgs
import io.minio.StatObjectArgs
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component
import java.io.ByteArrayInputStream

/**
 * MinIO/S3 connection settings. Defaults target the local docker-compose MinIO; in
 * production they come from MINIO_ENDPOINT / MINIO_ACCESS_KEY / MINIO_SECRET_KEY /
 * MINIO_BUCKET and can point at any S3-compatible service.
 */
@ConfigurationProperties("nimba.minio")
data class MinioSettings(
    val endpoint: String = "http://localhost:9000",
    val accessKey: String = "nimba",
    val secretKey: String = "nimba-secret",
    val bucket: String = "nimba",
)

/** Files in one MinIO/S3 bucket, created on first write. No connection is made at start-up. */
@Component
@ConditionalOnProperty(name = ["nimba.storage.backend"], havingValue = "minio", matchIfMissing = true)
class MinioObjectStore(
    private val settings: MinioSettings,
) : ObjectStore {
    private val client: MinioClient =
        MinioClient
            .builder()
            .endpoint(settings.endpoint)
            .credentials(settings.accessKey, settings.secretKey)
            .build()

    override fun put(
        key: String,
        contentType: String,
        bytes: ByteArray,
    ) {
        ensureBucket()
        ByteArrayInputStream(bytes).use { stream ->
            client.putObject(
                PutObjectArgs
                    .builder()
                    .bucket(settings.bucket)
                    .`object`(key)
                    .stream(stream, bytes.size.toLong(), -1)
                    .contentType(contentType)
                    .build(),
            )
        }
    }

    override fun get(key: String): StoredObject {
        val stat =
            client.statObject(
                StatObjectArgs
                    .builder()
                    .bucket(settings.bucket)
                    .`object`(key)
                    .build(),
            )
        val bytes =
            client
                .getObject(
                    GetObjectArgs
                        .builder()
                        .bucket(settings.bucket)
                        .`object`(key)
                        .build(),
                ).use { it.readAllBytes() }
        return StoredObject(bytes, stat.contentType() ?: DEFAULT_CONTENT_TYPE)
    }

    override fun delete(key: String) {
        client.removeObject(
            RemoveObjectArgs
                .builder()
                .bucket(settings.bucket)
                .`object`(key)
                .build(),
        )
    }

    private fun ensureBucket() {
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(settings.bucket).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(settings.bucket).build())
        }
    }
}

internal const val DEFAULT_CONTENT_TYPE = "application/octet-stream"
