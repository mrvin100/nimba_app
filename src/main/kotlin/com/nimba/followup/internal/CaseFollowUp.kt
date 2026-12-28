package com.nimba.followup.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * The dates the DCM records after the signature: the mise en place, which starts
 * the repayment, and the closing. The closing note itself is the workflow event's
 * comment, so the timeline shows it like every other decision.
 */
@Entity
@Table(name = "case_followup")
class CaseFollowUp(
    @Column(name = "credit_case_id", nullable = false, unique = true, updatable = false)
    val creditCaseId: UUID,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(name = "mise_en_place_date")
    var miseEnPlaceDate: LocalDate? = null

    @Column(name = "mise_en_place_by")
    var miseEnPlaceBy: UUID? = null

    @Column(name = "cloture_date")
    var clotureDate: LocalDate? = null

    @Column(name = "cloture_by")
    var clotureBy: UUID? = null

    @Column(name = "cloture_note")
    var clotureNote: String? = null

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
}
