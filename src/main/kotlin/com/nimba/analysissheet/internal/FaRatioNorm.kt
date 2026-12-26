package com.nimba.analysissheet.internal

import com.nimba.analysissheet.FaRatio
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.math.BigDecimal
import java.time.Instant

/** An admin's override of one ratio's norm; a ratio with no row uses [FaRatio.defaultThreshold]. */
@Entity
@Table(name = "fa_ratio_norm")
class FaRatioNorm(
    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, updatable = false)
    val ratio: FaRatio,
    @Column(name = "threshold", nullable = false)
    var threshold: BigDecimal,
) {
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
}

interface FaRatioNormRepository : JpaRepository<FaRatioNorm, FaRatio>
