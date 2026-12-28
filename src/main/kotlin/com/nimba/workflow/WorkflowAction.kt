package com.nimba.workflow

/**
 * A move an actor can make on a dossier. The workflow service maps each action to a
 * status transition given the dossier's current state and the actor's direction.
 * REQUEST_CHANGES, REQUEST_COMPLETION, REJECT, ARCHIVE and CLOSE require a comment.
 */
enum class WorkflowAction {
    /** DRI sends a constituted dossier into review (BROUILLON → EN_REVUE_DCM). */
    SUBMIT,

    /** DRI submits the applied corrections (CORRECTIONS_DRI / A_COMPLETER → EN_VERIFICATION_DCM). */
    SUBMIT_CORRECTIONS,

    /** A reviewer approves this stage (DCM → DRC; DRC avis favorable → vérification DCM; comité needs two). */
    APPROVE,

    /**
     * Returns the dossier to the DRI: from EN_REVUE_DCM back to BROUILLON (the
     * review loop), from EN_REVUE_DRC or EN_VERIFICATION_DCM to CORRECTIONS_DRI
     * (the post-DRC lane), and from SIGNE back to EN_SIGNATURE when the DCM finds
     * a signed piece to redo.
     */
    REQUEST_CHANGES,

    /** The comité returns the dossier to the DRI to add documents / restructure (→ A_COMPLETER). */
    REQUEST_COMPLETION,

    /** DCM sends the verified dossier to the comité (EN_VERIFICATION_DCM → PRET_POUR_COMITE). */
    SEND_TO_COMITE,

    /** The comité rejects the dossier; it goes to the DCM for explicit archiving (→ EN_ARCHIVAGE). */
    REJECT,

    /** DCM records the final archiving note after a comité rejection (→ REJETE, dossier archivé). */
    ARCHIVE,

    /**
     * Opens the collection of the client's signed pieces once the PV is final
     * (APPROUVE → EN_SIGNATURE). Driven by the follow-up module, never the
     * workflow endpoint.
     */
    OPEN_SIGNATURE,

    /** DRI declares every signed piece received and scanned (EN_SIGNATURE → SIGNE). */
    DECLARE_SIGNED,

    /** DCM confirms the mise en place after checking the pieces (SIGNE → EN_COURS). */
    CONFIRM_SETUP,

    /** DCM closes the repaid dossier with a closing note (EN_COURS → CLOTURE). */
    CLOSE,
}
