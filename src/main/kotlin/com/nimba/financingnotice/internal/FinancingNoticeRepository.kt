package com.nimba.financingnotice.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface FinancingNoticeRepository : JpaRepository<FinancingNotice, UUID> {
    fun findByCreditCaseId(creditCaseId: UUID): FinancingNotice?

    fun existsByCreditCaseId(creditCaseId: UUID): Boolean

    fun deleteByCreditCaseId(creditCaseId: UUID)
}
