package com.nimba.analysissheet

import com.nimba.creditcase.FaVariant

/**
 * Which sections apply to a given FA variant, in the exported document's order.
 * The single source of truth the sections endpoint and its edit gate both read
 * from — a section key not returned here can never be fetched or written for
 * that case.
 */
object FaSectionRegistry {
    private val COVER =
        listOf(
            FaSectionKey.COVER_INFOS_DEMANDE,
            FaSectionKey.COVER_PROPOSITION,
            FaSectionKey.COVER_CONDITIONS_BANQUE,
            FaSectionKey.COVER_GARANTIES,
        )

    // Identical for both leasing variants; SANS_CONTRAT appends the optional
    // payer synthesis right after.
    private val PILIER_1 =
        listOf(
            FaSectionKey.PILIER1_INFOS_GENERALES,
            FaSectionKey.PILIER1_SIGNATAIRES,
            FaSectionKey.PILIER1_POUVOIRS,
            FaSectionKey.PILIER1_MOUVEMENTS,
            FaSectionKey.PILIER1_RENTABILITE_COMPTE,
            FaSectionKey.PILIER1_ACTIONNARIAT,
            FaSectionKey.PILIER1_MORALITE,
            FaSectionKey.PILIER1_PERSONNES_CLES,
            FaSectionKey.PILIER1_ORGANIGRAMME,
            FaSectionKey.PILIER1_RELATIONS_BANCAIRES,
            FaSectionKey.PILIER1_LOGISTIQUE,
            FaSectionKey.PILIER1_CLIENTS,
            FaSectionKey.PILIER1_FOURNISSEURS,
            FaSectionKey.PILIER1_CONTRATS_REALISES,
            FaSectionKey.PILIER1_ENGAGEMENTS_NOS_LIVRES,
            FaSectionKey.PILIER1_ENGAGEMENTS_CONFRERES,
            FaSectionKey.PILIER1_CENTRALE_RISQUES,
            FaSectionKey.PILIER1_ENGAGEMENTS_APPARENTES,
            FaSectionKey.PILIER1_ENGAGEMENTS_EXTRA_BANCAIRES,
            FaSectionKey.PILIER1_BILAN,
            FaSectionKey.PILIER1_COMPTE_RESULTAT,
            FaSectionKey.PILIER1_RATIOS,
            FaSectionKey.PILIER1_SYNTHESE,
        )

    // Pilier 2 opens on the contract (dossier with contract) or on the market
    // (dossier without), then both share 2.6 to 2.10.
    private val PILIER_2_AVEC_CONTRAT =
        listOf(
            FaSectionKey.PILIER2_CONTRAT,
            FaSectionKey.PILIER2_CONNAISSANCE_MO,
            FaSectionKey.PILIER2_ENCAISSEMENTS,
            FaSectionKey.PILIER2_ANALYSE_FINANCIERE_CONTRAT,
            FaSectionKey.PILIER2_PLAN_TRESORERIE,
        )

    private val PILIER_2_SANS_CONTRAT =
        listOf(
            FaSectionKey.PILIER2_MARCHE_PRESENTATION,
            FaSectionKey.PILIER2_MARCHE_DEMANDE,
            FaSectionKey.PILIER2_MARCHE_OFFRE,
            FaSectionKey.PILIER2_MARCHE_CONCURRENCE,
            FaSectionKey.PILIER2_POSITIONNEMENT,
        )

    private val PILIER_2_SHARED =
        listOf(
            FaSectionKey.PILIER2_BESOINS,
            FaSectionKey.PILIER2_EQUIPEMENT,
            FaSectionKey.PILIER2_MOTIF_TECHNIQUE,
            FaSectionKey.PILIER2_ADOSSEMENT,
            FaSectionKey.PILIER2_H1_PRODUCTION,
            FaSectionKey.PILIER2_H1_CHARGES,
            FaSectionKey.PILIER2_H1_CEP,
            FaSectionKey.PILIER2_H2_PRODUCTION,
            FaSectionKey.PILIER2_H2_CHARGES,
            FaSectionKey.PILIER2_H2_CEP,
            FaSectionKey.PILIER2_CEP_COMMENTAIRE,
            FaSectionKey.PILIER2_RENTABILITE_BANQUE,
            FaSectionKey.PILIER2_SIMULATION_FINANCEMENT,
        )

    private val PILIER_3 =
        listOf(
            FaSectionKey.PILIER3_RISQUES,
            FaSectionKey.PILIER3_SURETES,
        )

    private val CONCLUSION =
        listOf(
            FaSectionKey.CONCLUSION_POINTS_FORTS,
            FaSectionKey.CONCLUSION_POINTS_FAIBLES,
            FaSectionKey.CONCLUSION_OPPORTUNITES,
            FaSectionKey.CONCLUSION_ARTICULATION,
            FaSectionKey.CONCLUSION_FOURNISSEUR,
            FaSectionKey.CONCLUSION_CONDITIONS_ACQUISITION,
        )

    private val OBSERVATIONS = listOf(FaSectionKey.OBSERVATIONS_REPONSES)

    private val ANNEXES_SANS_CONTRAT =
        listOf(
            FaSectionKey.ANNEXE_PAYEUR_BILAN,
            FaSectionKey.ANNEXE_PAYEUR_COMPTE_RESULTAT,
            FaSectionKey.ANNEXE_LISTE_CLIENTS,
        )

    /**
     * Sections the analyst fills only when a dossier needs them (the payer's
     * synthesis and annexes of a dossier without contract): left empty, the
     * export leaves them out instead of printing « RAS ».
     */
    val OPTIONAL: Set<FaSectionKey> = setOf(FaSectionKey.PILIER1_SYNTHESE_PAYEUR) + ANNEXES_SANS_CONTRAT

    private val LEASING_AVEC_CONTRAT_SECTIONS =
        COVER + PILIER_1 + PILIER_2_AVEC_CONTRAT + PILIER_2_SHARED + PILIER_3 + CONCLUSION + OBSERVATIONS

    private val LEASING_SANS_CONTRAT_SECTIONS =
        COVER + PILIER_1 + FaSectionKey.PILIER1_SYNTHESE_PAYEUR + PILIER_2_SANS_CONTRAT + PILIER_2_SHARED +
            PILIER_3 + CONCLUSION + OBSERVATIONS + ANNEXES_SANS_CONTRAT

    fun sectionsFor(variant: FaVariant): List<FaSectionKey> =
        when (variant) {
            FaVariant.LEASING_AVEC_CONTRAT -> LEASING_AVEC_CONTRAT_SECTIONS
            FaVariant.LEASING_SANS_CONTRAT -> LEASING_SANS_CONTRAT_SECTIONS
            // MC2/MUFFA's FA structure has not been provided yet — no sections
            // apply until it is.
            FaVariant.MC2_MUFFA -> emptyList()
        }
}
