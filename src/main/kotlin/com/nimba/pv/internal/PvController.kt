package com.nimba.pv.internal

import com.nimba.identity.Department
import com.nimba.identity.IdentityModuleApi
import com.nimba.pv.PvModuleApi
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
@RequestMapping("/credit-cases/{caseId}/pv")
class PvController(
    private val pvs: PvModuleApi,
    private val docxExport: PvDocxExportService,
    private val currentUser: CurrentUser,
    private val identity: IdentityModuleApi,
) {
    /**
     * Who can be named on the PV, so the DCM picks a name instead of typing it:
     * the président is a comité member, the rapporteur a comité or DCM member.
     */
    @GetMapping("/participants")
    fun participants(
        @PathVariable caseId: UUID,
    ): PvParticipantsResponse {
        val comite = identity.membersOf(Department.COMITE).map { it.fullName }
        val dcm = identity.membersOf(Department.DCM).map { it.fullName }
        return PvParticipantsResponse(
            rapporteurs = (comite + dcm).distinct().sorted(),
            presidents = comite.distinct().sorted(),
        )
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: CreatePvRequest,
    ): PvResponse = pvs.create(request.toCommand(caseId, currentUser.id())).toResponse()

    @GetMapping
    fun get(
        @PathVariable caseId: UUID,
    ): PvResponse = pvs.findByCase(caseId)?.toResponse() ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun PV pour ce dossier")

    @PutMapping
    fun updateDraft(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: UpdatePvDraftRequest,
    ): PvResponse = pvs.updateDraft(caseId, request.toCommand()).toResponse()

    @PostMapping("/finalize")
    fun finalize(
        @PathVariable caseId: UUID,
    ): PvResponse = pvs.finalize(caseId, currentUser.id()).toResponse()

    /** Only reachable once the PV is FINAL — a draft has no snapshot to print. */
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
