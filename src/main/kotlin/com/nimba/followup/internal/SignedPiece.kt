package com.nimba.followup.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/**
 * One piece the DRI collects from the client after the comité (a signed contract,
 * the traites, a guarantee to set up...). The list is free: it starts from a
 * default set and the DRI adds, renames or removes pieces as the dossier needs.
 * A piece counts as received once its scan is attached.
 */
@Entity
@Table(name = "followup_piece")
class SignedPiece(
    @Column(name = "credit_case_id", nullable = false, updatable = false)
    val creditCaseId: UUID,
    @Column(name = "label", nullable = false)
    var label: String,
    @Column(name = "position", nullable = false)
    var position: Int,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(name = "file_name")
    var fileName: String? = null

    @Column(name = "content_type")
    var contentType: String? = null

    @Column(name = "size_bytes")
    var sizeBytes: Long? = null

    @Column(name = "storage_key")
    var storageKey: String? = null

    @Column(name = "received_at")
    var receivedAt: Instant? = null

    @Column(name = "received_by")
    var receivedBy: UUID? = null

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()

    val received: Boolean get() = storageKey != null
}
