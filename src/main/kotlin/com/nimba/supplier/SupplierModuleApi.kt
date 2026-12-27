package com.nimba.supplier

import java.util.UUID

/** The supplier referential's public API. */
interface SupplierModuleApi {
    fun list(): List<SupplierInfo>

    fun findById(id: UUID): SupplierInfo?

    fun create(command: SaveSupplierCommand): SupplierInfo

    /** Replaces a supplier's details; 404 if unknown. Every dossier that uses it prints the new details. */
    fun update(
        id: UUID,
        command: SaveSupplierCommand,
    ): SupplierInfo
}
