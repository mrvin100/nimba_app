package com.nimba.followup.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface SignedPieceRepository : JpaRepository<SignedPiece, UUID> {
    fun findByCreditCaseIdOrderByPositionAsc(creditCaseId: UUID): List<SignedPiece>

    fun existsByCreditCaseId(creditCaseId: UUID): Boolean

    fun deleteByCreditCaseId(creditCaseId: UUID)
}
