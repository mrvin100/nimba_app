package com.nimba.supplier.internal

import com.nimba.supplier.SaveSupplierCommand
import com.nimba.supplier.SupplierInfo
import com.nimba.supplier.SupplierModuleApi
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class SupplierRequest(
    @field:NotBlank
    @field:Size(max = 200, message = "200 caractères maximum")
    val raisonSociale: String,
    @field:Size(max = 100, message = "100 caractères maximum")
    val formeJuridique: String? = null,
    @field:Size(max = 100, message = "100 caractères maximum")
    val capitalSocial: String? = null,
    @field:Size(max = 300, message = "300 caractères maximum")
    val siegeSocial: String? = null,
    @field:Size(max = 100, message = "100 caractères maximum")
    val rccm: String? = null,
    @field:Size(max = 200, message = "200 caractères maximum")
    val representantNom: String? = null,
    @field:Size(max = 100, message = "100 caractères maximum")
    val representantFonction: String? = null,
) {
    fun toCommand(): SaveSupplierCommand =
        SaveSupplierCommand(raisonSociale, formeJuridique, capitalSocial, siegeSocial, rccm, representantNom, representantFonction)
}

/** The supplier referential, shared by the DRI (fiche d'analyse) and the DCM (bons de commande et à livrer). */
@RestController
@RequestMapping("/suppliers")
class SupplierController(
    private val suppliers: SupplierModuleApi,
) {
    @GetMapping
    fun list(): List<SupplierInfo> = suppliers.list()

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @Valid @RequestBody request: SupplierRequest,
    ): SupplierInfo = suppliers.create(request.toCommand())

    @PutMapping("/{id}")
    fun update(
        @PathVariable id: UUID,
        @Valid @RequestBody request: SupplierRequest,
    ): SupplierInfo = suppliers.update(id, request.toCommand())
}
