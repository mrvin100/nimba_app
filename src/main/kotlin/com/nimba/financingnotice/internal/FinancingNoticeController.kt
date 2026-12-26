package com.nimba.financingnotice.internal

import com.nimba.financingnotice.FinancingNoticeModuleApi
import com.nimba.shared.CurrentUser
import jakarta.validation.Valid
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

@RestController
@RequestMapping("/credit-cases/{caseId}/notification")
class FinancingNoticeController(
    private val notices: FinancingNoticeModuleApi,
    private val docxExport: FinancingNoticeDocxExportService,
    private val currentUser: CurrentUser,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: FinancingNoticeRequest,
    ): FinancingNoticeResponse = notices.create(request.toCommand(caseId, currentUser.id())).toResponse()

    @PutMapping
    fun update(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: FinancingNoticeRequest,
    ): FinancingNoticeResponse = notices.update(request.toCommand(caseId, currentUser.id())).toResponse()

    @GetMapping
    fun get(
        @PathVariable caseId: UUID,
    ): FinancingNoticeResponse =
        notices.findByCase(caseId)?.toResponse()
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune notification de financement pour ce dossier")

    @GetMapping("/export/docx")
    fun exportDocx(
        @PathVariable caseId: UUID,
    ): ResponseEntity<ByteArray> {
        val export = docxExport.export(caseId)
        return ResponseEntity
            .ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"${export.filename}\"")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
            .body(export.content)
    }
}
