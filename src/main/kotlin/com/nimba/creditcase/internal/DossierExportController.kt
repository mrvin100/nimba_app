package com.nimba.creditcase.internal

import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** Downloads the constituted dossier as one ZIP with its bordereau (every review direction can read it). */
@RestController
class DossierExportController(
    private val dossierExport: DossierExportService,
) {
    @GetMapping("/credit-cases/{caseId}/export/zip")
    fun exportZip(
        @PathVariable caseId: UUID,
    ): ResponseEntity<ByteArray> {
        val export = dossierExport.export(caseId)
        return ResponseEntity
            .ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"${export.filename}\"")
            .contentType(MediaType.parseMediaType("application/zip"))
            .body(export.content)
    }
}
