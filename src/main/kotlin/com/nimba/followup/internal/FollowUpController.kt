package com.nimba.followup.internal

import com.nimba.shared.CurrentUser
import jakarta.validation.Valid
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import java.util.UUID

/**
 * The follow-up after the comité. Every review direction reads it (the GET rule);
 * the pieces and the declaration are DRI acts (the general credit-cases rule), while
 * opening the signature, sending pieces back, the mise en place and the closing are
 * DCM acts (the DCM matcher in SecurityConfig). Each mutation answers with the new
 * state so the screen redraws from one response.
 */
@RestController
@RequestMapping("/credit-cases/{caseId}/suivi")
class FollowUpController(
    private val followUp: FollowUpService,
    private val currentUser: CurrentUser,
) {
    @GetMapping
    fun state(
        @PathVariable caseId: UUID,
    ): FollowUpStateResponse = followUp.state(caseId, currentUser.id())

    @PostMapping("/ouvrir")
    fun open(
        @PathVariable caseId: UUID,
    ): FollowUpStateResponse {
        followUp.openSignature(caseId, currentUser.id())
        return state(caseId)
    }

    @PostMapping("/pieces")
    fun addPiece(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: SignedPieceRequest,
    ): FollowUpStateResponse {
        followUp.addPiece(caseId, request.label)
        return state(caseId)
    }

    @PutMapping("/pieces/{pieceId}")
    fun renamePiece(
        @PathVariable caseId: UUID,
        @PathVariable pieceId: UUID,
        @Valid @RequestBody request: SignedPieceRequest,
    ): FollowUpStateResponse {
        followUp.renamePiece(caseId, pieceId, request.label)
        return state(caseId)
    }

    @DeleteMapping("/pieces/{pieceId}")
    fun deletePiece(
        @PathVariable caseId: UUID,
        @PathVariable pieceId: UUID,
    ): FollowUpStateResponse {
        followUp.deletePiece(caseId, pieceId)
        return state(caseId)
    }

    @PostMapping("/pieces/{pieceId}/fichier", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun attachScan(
        @PathVariable caseId: UUID,
        @PathVariable pieceId: UUID,
        @RequestParam("file") file: MultipartFile,
    ): FollowUpStateResponse {
        followUp.attachScan(
            caseId,
            pieceId,
            file.originalFilename ?: "fichier",
            file.contentType ?: "application/octet-stream",
            file.bytes,
            currentUser.id(),
        )
        return state(caseId)
    }

    @DeleteMapping("/pieces/{pieceId}/fichier")
    fun removeScan(
        @PathVariable caseId: UUID,
        @PathVariable pieceId: UUID,
    ): FollowUpStateResponse {
        followUp.removeScan(caseId, pieceId)
        return state(caseId)
    }

    @GetMapping("/pieces/{pieceId}/fichier")
    fun downloadScan(
        @PathVariable caseId: UUID,
        @PathVariable pieceId: UUID,
    ): ResponseEntity<ByteArray> {
        val file = followUp.readScan(caseId, pieceId)
        return ResponseEntity
            .ok()
            .contentType(MediaType.parseMediaType(file.contentType))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"${file.fileName.replace("\"", "")}\"")
            .body(file.bytes)
    }

    @PostMapping("/signe")
    fun declareSigned(
        @PathVariable caseId: UUID,
    ): FollowUpStateResponse {
        followUp.declareSigned(caseId, currentUser.id())
        return state(caseId)
    }

    @PostMapping("/retour")
    fun returnForCorrection(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: FollowUpReturnRequest,
    ): FollowUpStateResponse {
        followUp.returnForCorrection(caseId, currentUser.id(), request.comment)
        return state(caseId)
    }

    @PostMapping("/mise-en-place")
    fun confirmSetup(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: FollowUpSetupRequest,
    ): FollowUpStateResponse {
        followUp.confirmSetup(caseId, currentUser.id(), request.date)
        return state(caseId)
    }

    @PostMapping("/cloture")
    fun close(
        @PathVariable caseId: UUID,
        @Valid @RequestBody request: FollowUpCloseRequest,
    ): FollowUpStateResponse {
        followUp.close(caseId, currentUser.id(), request.date, request.note)
        return state(caseId)
    }
}
