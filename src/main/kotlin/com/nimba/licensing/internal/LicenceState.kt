package com.nimba.licensing.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

/**
 * The installation's single licence row (id 1, created by the migration): when
 * the installation first started (the trial runs from there), the latest time it
 * has seen (so moving the computer's clock back does not reopen a licence), and
 * the installed licence. Kept in the database so it travels with every backup.
 */
@Entity
@Table(name = "licence_state")
class LicenceState(
    @Id
    val id: Short = SINGLETON_ID,
    @Column(name = "first_started_at", nullable = false)
    val firstStartedAt: Instant,
    @Column(name = "last_seen_at", nullable = false)
    var lastSeenAt: Instant,
    @Column(name = "token")
    var token: String? = null,
    @Column(name = "installed_at")
    var installedAt: Instant? = null,
    @Column(name = "installed_by")
    var installedBy: UUID? = null,
) {
    companion object {
        const val SINGLETON_ID: Short = 1
    }
}

interface LicenceStateRepository : JpaRepository<LicenceState, Short>
