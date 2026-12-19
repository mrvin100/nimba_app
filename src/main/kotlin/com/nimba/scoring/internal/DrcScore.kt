package com.nimba.scoring.internal

import com.nimba.analysissheet.FaPilier
import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Embeddable
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/** One pillar's mark within a scoring, with the weight it carried at the time. */
@Embeddable
class DrcScoreLine(
    @Enumerated(EnumType.STRING)
    @Column(name = "pilier", nullable = false)
    val pilier: FaPilier,
    @Column(name = "weight_pct", nullable = false)
    val weightPct: Int,
    @Column(name = "mark", nullable = false)
    val mark: Int,
    @Column(name = "comment")
    val comment: String?,
)

/**
 * One scoring of a dossier by the DRC: a mark per pillar and the weighted final
 * score. Never edited: scoring again records a new version, so every earlier
 * scoring stays as it was given.
 */
@Entity
@Table(name = "drc_score")
class DrcScore(
    @Column(name = "credit_case_id", nullable = false, updatable = false)
    val creditCaseId: UUID,
    @Column(name = "version_number", nullable = false, updatable = false)
    val versionNumber: Int,
    @Column(name = "scored_by", nullable = false, updatable = false)
    val scoredBy: UUID,
    @Column(name = "final_score", nullable = false, updatable = false)
    val finalScore: BigDecimal,
    @Column(name = "observation", updatable = false)
    val observation: String?,
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "drc_score_line", joinColumns = [JoinColumn(name = "score_id")])
    val lines: MutableList<DrcScoreLine> = mutableListOf(),
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(name = "scored_at", nullable = false, updatable = false)
    val scoredAt: Instant = Instant.now()
}
