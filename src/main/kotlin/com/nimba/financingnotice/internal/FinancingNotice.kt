package com.nimba.financingnotice.internal

import com.nimba.creditcase.GuaranteeConvention
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * A dossier's notification de financement. Only the letter's own data is
 * stored here; the decision it notifies is read from the finalized PV each
 * time (see [com.nimba.financingnotice.FinancingNoticeInfo]).
 * [creditCaseId] references the credit-case aggregate by id only.
 */
@Entity
@Table(name = "financing_notice")
class FinancingNotice(
    @Column(name = "credit_case_id", nullable = false, updatable = false, unique = true)
    val creditCaseId: UUID,
    @Column(name = "created_by", nullable = false, updatable = false)
    val createdBy: UUID,
    @Column(name = "reference", length = 100)
    var reference: String?,
    @Column(name = "notice_date", nullable = false)
    var noticeDate: LocalDate,
    @Column(name = "destinataire_fonction", nullable = false, length = 100)
    var destinataireFonction: String,
    @Column(name = "destinataire_civilite", length = 20)
    var destinataireCivilite: String?,
    @Column(name = "objet_financement", columnDefinition = "TEXT")
    var objetFinancement: String?,
    @Enumerated(EnumType.STRING)
    @Column(name = "convention_garanties", length = 30)
    var conventionGaranties: GuaranteeConvention?,
    @Column(name = "signataire1_nom", nullable = false, length = 150)
    var signataire1Nom: String,
    @Column(name = "signataire1_titre", nullable = false, length = 150)
    var signataire1Titre: String,
    @Column(name = "signataire1_civilite", length = 20)
    var signataire1Civilite: String?,
    @Column(name = "signataire2_nom", nullable = false, length = 150)
    var signataire2Nom: String,
    @Column(name = "signataire2_titre", nullable = false, length = 150)
    var signataire2Titre: String,
    @Column(name = "signataire2_civilite", length = 20)
    var signataire2Civilite: String?,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
}
