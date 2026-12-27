package com.nimba.supplier.internal

import com.nimba.supplier.SaveSupplierCommand
import com.nimba.supplier.SupplierInfo
import com.nimba.supplier.SupplierModuleApi
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.UUID

@Service
class SupplierModuleApiService(
    private val suppliers: SupplierRepository,
) : SupplierModuleApi {
    @Transactional(readOnly = true)
    override fun list(): List<SupplierInfo> = suppliers.findAllByOrderByRaisonSocialeAsc().map { it.toInfo() }

    @Transactional(readOnly = true)
    override fun findById(id: UUID): SupplierInfo? = suppliers.findById(id).map { it.toInfo() }.orElse(null)

    @Transactional
    override fun create(command: SaveSupplierCommand): SupplierInfo =
        suppliers.save(Supplier(command.raisonSociale.trim()).apply { apply(command) }).toInfo()

    @Transactional
    override fun update(
        id: UUID,
        command: SaveSupplierCommand,
    ): SupplierInfo {
        val supplier = suppliers.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Fournisseur introuvable") }
        supplier.raisonSociale = command.raisonSociale.trim()
        supplier.apply(command)
        supplier.updatedAt = Instant.now()
        return supplier.toInfo()
    }
}

private fun Supplier.apply(command: SaveSupplierCommand) {
    formeJuridique = command.formeJuridique.clean()
    capitalSocial = command.capitalSocial.clean()
    siegeSocial = command.siegeSocial.clean()
    rccm = command.rccm.clean()
    representantNom = command.representantNom.clean()
    representantFonction = command.representantFonction.clean()
}

private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private fun Supplier.toInfo(): SupplierInfo =
    SupplierInfo(
        id = requireNotNull(id),
        raisonSociale = raisonSociale,
        formeJuridique = formeJuridique,
        capitalSocial = capitalSocial,
        siegeSocial = siegeSocial,
        rccm = rccm,
        representantNom = representantNom,
        representantFonction = representantFonction,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
