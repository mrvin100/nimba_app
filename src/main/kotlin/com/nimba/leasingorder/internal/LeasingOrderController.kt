package com.nimba.leasingorder.internal

import com.nimba.leasingorder.LeasingOrderInfo
import com.nimba.leasingorder.LeasingOrderKind
import com.nimba.leasingorder.LeasingOrderModuleApi
import com.nimba.leasingorder.OrderSignatory
import com.nimba.leasingorder.SaveLeasingOrderCommand
import com.nimba.shared.CurrentUser
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class OrderSignatoryRequest(
    @field:NotBlank
    @field:Size(max = 150, message = "150 caractères maximum")
    val nom: String,
    @field:NotBlank
    @field:Size(max = 150, message = "150 caractères maximum")
    val titre: String,
    @field:Size(max = 20, message = "20 caractères maximum")
    val civilite: String? = null,
)

data class LeasingOrderRequest(
    @field:Size(max = 50, message = "50 caractères maximum")
    val numeroContratLeasing: String? = null,
    val supplierId: UUID? = null,
    @field:NotBlank
    @field:Size(max = 500, message = "500 caractères maximum")
    val materiel: String,
    val dateLivraison: LocalDate? = null,
    @field:DecimalMin("0")
    val prixTtc: BigDecimal? = null,
    @field:Size(max = 2000, message = "2000 caractères maximum")
    val conditionsReglement: String? = null,
    @field:NotNull
    val documentDate: LocalDate?,
    @field:Valid
    @field:NotNull
    val signataire1: OrderSignatoryRequest?,
    @field:Valid
    @field:NotNull
    val signataire2: OrderSignatoryRequest?,
)

/**
 * A dossier's bon de commande (`/bons/commande`) and bon à livrer
 * (`/bons/livraison`). Generated and edited by the DCM once the PV is final,
 * like the notification; read by every reviewing direction.
 */
@RestController
@RequestMapping("/credit-cases/{caseId}/bons/{kind}")
class LeasingOrderController(
    private val orders: LeasingOrderModuleApi,
    private val docx: LeasingOrderDocxExportService,
    private val currentUser: CurrentUser,
) {
    @GetMapping
    fun get(
        @PathVariable caseId: UUID,
        @PathVariable kind: String,
    ): LeasingOrderInfo =
        orders.find(caseId, kindOf(kind))
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun ${kindOf(kind).title.lowercase()} pour ce dossier")

    @PutMapping
    fun save(
        @PathVariable caseId: UUID,
        @PathVariable kind: String,
        @Valid @RequestBody request: LeasingOrderRequest,
    ): LeasingOrderInfo =
        orders.save(
            SaveLeasingOrderCommand(
                creditCaseId = caseId,
                actorId = currentUser.id(),
                kind = kindOf(kind),
                numeroContratLeasing = request.numeroContratLeasing,
                supplierId = request.supplierId,
                materiel = request.materiel,
                dateLivraison = request.dateLivraison,
                prixTtc = request.prixTtc,
                conditionsReglement = request.conditionsReglement,
                documentDate = requireNotNull(request.documentDate),
                signataire1 = requireNotNull(request.signataire1).let { OrderSignatory(it.nom, it.titre, it.civilite) },
                signataire2 = requireNotNull(request.signataire2).let { OrderSignatory(it.nom, it.titre, it.civilite) },
            ),
        )

    @GetMapping("/export/docx")
    fun exportDocx(
        @PathVariable caseId: UUID,
        @PathVariable kind: String,
    ): ResponseEntity<ByteArray> {
        val export = docx.export(caseId, kindOf(kind))
        return ResponseEntity
            .ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"${export.filename}\"")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
            .body(export.content)
    }

    private fun kindOf(path: String): LeasingOrderKind =
        LeasingOrderKind.fromPath(path) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Document inconnu")
}
