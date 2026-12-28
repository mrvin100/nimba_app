package com.nimba.followup.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface CaseFollowUpRepository : JpaRepository<CaseFollowUp, UUID> {
    fun findByCreditCaseId(creditCaseId: UUID): CaseFollowUp?

    fun deleteByCreditCaseId(creditCaseId: UUID)
}
