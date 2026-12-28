package com.nimba.workflow.internal

import com.nimba.creditcase.DossierFile
import com.nimba.creditcase.DossierPiece
import com.nimba.creditcase.DossierPieceProvider
import com.nimba.identity.IdentityModuleApi
import com.nimba.workflow.WorkflowAction
import com.nimba.workflow.WorkflowStatus
import org.springframework.stereotype.Component
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Where the dossier stands, with its full history as a CSV in the ZIP (who did what, when, and why). */
@Component
class WorkflowDossierPieces(
    private val workflows: CaseWorkflowRepository,
    private val events: WorkflowEventRepository,
    private val identity: IdentityModuleApi,
) : DossierPieceProvider {
    override fun pieces(creditCaseId: UUID): List<DossierPiece> {
        val workflow = workflows.findByCreditCaseId(creditCaseId) ?: return emptyList()
        val history = events.findByCreditCaseIdOrderByOccurredAtAsc(creditCaseId)
        val header = "Date;Acteur;Direction;Action;Statut avant;Statut après;Commentaire"
        val rows =
            history.map { event ->
                listOf(
                    DATE_TIME.format(event.occurredAt.atZone(ZONE)),
                    identity.findUser(event.actorId)?.fullName ?: "—",
                    event.actorDepartment.name,
                    ACTION_LABELS.getValue(event.action),
                    STATUS_LABELS.getValue(event.fromStatus),
                    STATUS_LABELS.getValue(event.toStatus),
                    event.comment.orEmpty(),
                ).joinToString(";") { it.csvCell() }
            }
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val csv = bom + (listOf(header) + rows).joinToString("\r\n").toByteArray(Charsets.UTF_8)
        return listOf(
            DossierPiece(
                order = 90,
                label = "Historique du dossier",
                status = "${STATUS_LABELS.getValue(workflow.status)} (${history.size} étape${if (history.size > 1) "s" else ""})",
                complete = true,
                files = listOf(DossierFile("07-historique-du-dossier.csv", csv)),
            ),
        )
    }

    private fun String.csvCell(): String =
        if (contains(';') || contains('"') || contains('\n') || contains('\r')) "\"${replace("\"", "\"\"")}\"" else this

    private companion object {
        val ZONE: ZoneId = ZoneId.of("Africa/Conakry")
        val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

        val STATUS_LABELS =
            mapOf(
                WorkflowStatus.BROUILLON to "Brouillon",
                WorkflowStatus.EN_REVUE_DCM to "En revue DCM",
                WorkflowStatus.EN_REVUE_DRC to "En analyse DRC",
                WorkflowStatus.CORRECTIONS_DRI to "Corrections DRI",
                WorkflowStatus.A_COMPLETER to "À compléter (DRI)",
                WorkflowStatus.EN_VERIFICATION_DCM to "En vérification DCM",
                WorkflowStatus.PRET_POUR_COMITE to "Prêt pour le comité",
                WorkflowStatus.APPROUVE to "Approuvé",
                WorkflowStatus.EN_ARCHIVAGE to "Archivage DCM",
                WorkflowStatus.REJETE to "Rejeté",
                WorkflowStatus.EN_SIGNATURE to "En signature",
                WorkflowStatus.SIGNE to "Signé",
                WorkflowStatus.EN_COURS to "En cours",
                WorkflowStatus.CLOTURE to "Clôturé",
            )

        val ACTION_LABELS =
            mapOf(
                WorkflowAction.SUBMIT to "Soumission à la revue",
                WorkflowAction.SUBMIT_CORRECTIONS to "Soumission des corrections",
                WorkflowAction.APPROVE to "Approbation",
                WorkflowAction.REQUEST_CHANGES to "Demande de modifications",
                WorkflowAction.REQUEST_COMPLETION to "Renvoi pour complément",
                WorkflowAction.SEND_TO_COMITE to "Envoi au comité",
                WorkflowAction.REJECT to "Rejet",
                WorkflowAction.ARCHIVE to "Archivage",
                WorkflowAction.OPEN_SIGNATURE to "Ouverture de la signature",
                WorkflowAction.DECLARE_SIGNED to "Déclaration des pièces signées",
                WorkflowAction.CONFIRM_SETUP to "Mise en place",
                WorkflowAction.CLOSE to "Clôture",
            )
    }
}
