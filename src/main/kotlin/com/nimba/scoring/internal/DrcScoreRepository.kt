package com.nimba.scoring.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface DrcScoreRepository : JpaRepository<DrcScore, UUID> {
    fun findByCreditCaseIdOrderByVersionNumberDesc(creditCaseId: UUID): List<DrcScore>

    fun deleteByCreditCaseId(creditCaseId: UUID)
}
