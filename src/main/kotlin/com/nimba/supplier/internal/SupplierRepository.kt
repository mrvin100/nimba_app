package com.nimba.supplier.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface SupplierRepository : JpaRepository<Supplier, UUID> {
    fun findAllByOrderByRaisonSocialeAsc(): List<Supplier>
}
