package com.nimba.leasingorder.internal

import com.nimba.leasingorder.LeasingOrderKind
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface LeasingOrderRepository : JpaRepository<LeasingOrder, UUID> {
    fun findByCreditCaseIdAndKind(
        creditCaseId: UUID,
        kind: LeasingOrderKind,
    ): LeasingOrder?

    fun deleteByCreditCaseId(creditCaseId: UUID)
}
