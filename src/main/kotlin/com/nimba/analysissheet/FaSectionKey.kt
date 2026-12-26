package com.nimba.analysissheet

/**
 * One section of the Fiche d'analyse, following the bank's December 2026
 * models, with and without contract. Declaration
 * order is the shared document order; [FaSectionRegistry] builds each variant's
 * exact ordered list. Enum names are storage keys (`analysis_sheet_section.
 * section_key`, VARCHAR(60)): the keys of the earlier structure were retired by
 * V46, before any real FA was captured.
 *
 * The per-key content JSON shapes live with their editors in the frontend;
 * [FaSectionType]'s KDoc documents the generic shape per type.
 */
enum class FaSectionKey(
    val pilier: FaPilier,
    val type: FaSectionType,
    val label: String,
) {
    // ---- Couverture -------------------------------------------------------
    COVER_INFOS_DEMANDE(FaPilier.COVER, FaSectionType.KEY_VALUE, "Informations sur la demande"),
    COVER_PROPOSITION(FaPilier.COVER, FaSectionType.NARRATIVE, "Proposition de décision"),
    COVER_CONDITIONS_BANQUE(FaPilier.COVER, FaSectionType.BOUND, "Conditions de banque"),
    COVER_GARANTIES(FaPilier.COVER, FaSectionType.BOUND, "Conditions de garantie"),

    // ---- Pilier 1 — Connaissance de l'entreprise --------------------------
    PILIER1_INFOS_GENERALES(FaPilier.PILIER_1, FaSectionType.BOUND, "1.1.1 Informations générales"),
    PILIER1_SIGNATAIRES(FaPilier.PILIER_1, FaSectionType.TABLE, "1.2.1 Principaux signataires dans le système"),
    PILIER1_POUVOIRS(FaPilier.PILIER_1, FaSectionType.NARRATIVE, "1.2.2 Pouvoir des signataires"),
    PILIER1_MOUVEMENTS(FaPilier.PILIER_1, FaSectionType.TABLE, "1.3 Fonctionnement du compte dans nos livres"),
    PILIER1_RENTABILITE_COMPTE(FaPilier.PILIER_1, FaSectionType.TABLE, "1.4 Rentabilité du compte dans nos livres"),
    PILIER1_ACTIONNARIAT(FaPilier.PILIER_1, FaSectionType.TABLE, "1.5 Structure de l'actionnariat"),
    PILIER1_MORALITE(FaPilier.PILIER_1, FaSectionType.TABLE, "1.5.1 Moralité et honorabilité des principaux actionnaires"),
    PILIER1_PERSONNES_CLES(FaPilier.PILIER_1, FaSectionType.TABLE, "1.6 Présentation des personnes clés de l'entreprise"),
    PILIER1_ORGANIGRAMME(FaPilier.PILIER_1, FaSectionType.IMAGE, "1.7 Organigramme de fonctionnement de l'activité"),
    PILIER1_RELATIONS_BANCAIRES(FaPilier.PILIER_1, FaSectionType.TABLE, "1.8 Les relations bancaires"),
    PILIER1_LOGISTIQUE(FaPilier.PILIER_1, FaSectionType.FLEX_TABLE, "1.9 Situation de la logistique de l'entreprise"),
    PILIER1_CLIENTS(FaPilier.PILIER_1, FaSectionType.TABLE, "1.10 Situation des clients"),
    PILIER1_FOURNISSEURS(FaPilier.PILIER_1, FaSectionType.TABLE, "1.11 Situation des fournisseurs"),
    PILIER1_CONTRATS_REALISES(FaPilier.PILIER_1, FaSectionType.TABLE, "1.12 Situation des contrats déjà réalisés"),
    PILIER1_ENGAGEMENTS_NOS_LIVRES(FaPilier.PILIER_1, FaSectionType.TABLE, "1.13.1.1 Dans nos livres"),
    PILIER1_ENGAGEMENTS_CONFRERES(FaPilier.PILIER_1, FaSectionType.NARRATIVE, "1.13.1.2 Chez les confrères"),
    PILIER1_CENTRALE_RISQUES(FaPilier.PILIER_1, FaSectionType.NARRATIVE, "1.13.1.3 La centrale de risques"),
    PILIER1_ENGAGEMENTS_APPARENTES(
        FaPilier.PILIER_1,
        FaSectionType.NARRATIVE,
        "1.13.1.4 Engagements sur sociétés et personnes apparentées",
    ),
    PILIER1_ENGAGEMENTS_EXTRA_BANCAIRES(FaPilier.PILIER_1, FaSectionType.TABLE, "1.13.1.5 Engagements extra-bancaires"),
    PILIER1_BILAN(FaPilier.PILIER_1, FaSectionType.FINANCIAL, "1.14.1 Bilan comptable"),
    PILIER1_COMPTE_RESULTAT(FaPilier.PILIER_1, FaSectionType.FINANCIAL, "1.14.2 Compte de résultat"),
    PILIER1_RATIOS(FaPilier.PILIER_1, FaSectionType.RATIOS, "Synthèse des ratios"),
    PILIER1_SYNTHESE(FaPilier.PILIER_1, FaSectionType.NARRATIVE, "Synthèse sur la connaissance de la relation"),

    /** SANS_CONTRAT only, optional: printed only when filled. */
    PILIER1_SYNTHESE_PAYEUR(FaPilier.PILIER_1, FaSectionType.TABLE, "Synthèse sur la connaissance du payeur"),

    // ---- Pilier 2 — AVEC_CONTRAT: le contrat ------------------------------
    PILIER2_CONTRAT(FaPilier.PILIER_2, FaSectionType.KEY_VALUE, "2.1 Présentation du contrat à financer"),
    PILIER2_CONNAISSANCE_MO(FaPilier.PILIER_2, FaSectionType.NARRATIVE, "2.2 Connaissance du maître d'ouvrage"),
    PILIER2_ENCAISSEMENTS(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "2.3 Historique des encaissements du contrat"),
    PILIER2_ANALYSE_FINANCIERE_CONTRAT(
        FaPilier.PILIER_2,
        FaSectionType.FLEX_TABLE,
        "2.4 Analyse financière du projet/contrat/marché à financer",
    ),
    PILIER2_PLAN_TRESORERIE(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "2.5 Plan de trésorerie du projet/contrat/marché à financer"),

    // ---- Pilier 2 — SANS_CONTRAT: le marché -------------------------------
    PILIER2_MARCHE_PRESENTATION(FaPilier.PILIER_2, FaSectionType.IMAGE, "2.1 Présentation et positionnement de l'entreprise"),
    PILIER2_MARCHE_DEMANDE(FaPilier.PILIER_2, FaSectionType.IMAGE, "2.2 Analyse de la demande"),
    PILIER2_MARCHE_OFFRE(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "2.3 Analyse de l'offre"),
    PILIER2_MARCHE_CONCURRENCE(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "2.4 Analyse de la concurrence"),
    PILIER2_POSITIONNEMENT(FaPilier.PILIER_2, FaSectionType.NARRATIVE, "2.5 Positionnement de l'entreprise"),

    // ---- Pilier 2 — shared: besoins, CEP, rentabilité ---------------------
    PILIER2_BESOINS(FaPilier.PILIER_2, FaSectionType.NARRATIVE, "2.6 Besoins exprimés"),
    PILIER2_EQUIPEMENT(FaPilier.PILIER_2, FaSectionType.TABLE, "2.7.1 L'équipement à acheter"),
    PILIER2_MOTIF_TECHNIQUE(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "2.7.2 Le motif technique"),
    PILIER2_ADOSSEMENT(FaPilier.PILIER_2, FaSectionType.KEY_VALUE, "2.7.3 Adossement du besoin à la capacité existante du client"),
    PILIER2_H1_PRODUCTION(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "Hypothèse H1 : Optimiste — hypothèse de production"),
    PILIER2_H1_CHARGES(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "Hypothèse H1 : Optimiste — hypothèse de charges"),
    PILIER2_H1_CEP(FaPilier.PILIER_2, FaSectionType.TABLE, "Hypothèse H1 : Optimiste — compte d'exploitation prévisionnel"),
    PILIER2_H2_PRODUCTION(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "Hypothèse H2 : Pessimiste — hypothèse de production"),
    PILIER2_H2_CHARGES(FaPilier.PILIER_2, FaSectionType.FLEX_TABLE, "Hypothèse H2 : Pessimiste — hypothèse de charges"),
    PILIER2_H2_CEP(FaPilier.PILIER_2, FaSectionType.TABLE, "Hypothèse H2 : Pessimiste — compte d'exploitation prévisionnel"),
    PILIER2_CEP_COMMENTAIRE(FaPilier.PILIER_2, FaSectionType.NARRATIVE, "Commentaire sur le compte d'exploitation prévisionnel"),
    PILIER2_RENTABILITE_BANQUE(FaPilier.PILIER_2, FaSectionType.COMPUTED, "2.9 Rentabilité pour la banque"),
    PILIER2_SIMULATION_FINANCEMENT(FaPilier.PILIER_2, FaSectionType.COMPUTED, "2.10 Simulation du financement"),

    // ---- Pilier 3 — Analyse des risques -----------------------------------
    PILIER3_RISQUES(FaPilier.PILIER_3, FaSectionType.TABLE, "3.2 Évaluation des risques génériques sur le produit"),
    PILIER3_SURETES(FaPilier.PILIER_3, FaSectionType.BOUND, "3.3 Présentation des sûretés"),

    // ---- Conclusion -------------------------------------------------------
    // The PV's points forts/faibles are BOUND to these two — captured once by
    // the analyst on the FA, never re-typed by the DCM when drafting the PV.
    CONCLUSION_POINTS_FORTS(FaPilier.CONCLUSION, FaSectionType.NARRATIVE, "Points forts"),
    CONCLUSION_POINTS_FAIBLES(FaPilier.CONCLUSION, FaSectionType.NARRATIVE, "Points faibles"),
    CONCLUSION_OPPORTUNITES(FaPilier.CONCLUSION, FaSectionType.NARRATIVE, "Opportunités à saisir"),
    CONCLUSION_ARTICULATION(FaPilier.CONCLUSION, FaSectionType.BOUND, "Articulation du financement"),
    CONCLUSION_FOURNISSEUR(FaPilier.CONCLUSION, FaSectionType.NARRATIVE, "Présentation du fournisseur"),
    CONCLUSION_CONDITIONS_ACQUISITION(FaPilier.CONCLUSION, FaSectionType.NARRATIVE, "Conditions d'acquisition de l'équipement"),

    // ---- Observations -----------------------------------------------------
    OBSERVATIONS_REPONSES(FaPilier.OBSERVATIONS, FaSectionType.OBSERVATIONS, "Observations"),

    // ---- Annexes — SANS_CONTRAT only, optional ----------------------------
    ANNEXE_PAYEUR_BILAN(FaPilier.ANNEXES, FaSectionType.FINANCIAL, "Annexe 1.1 Bilan du payeur"),
    ANNEXE_PAYEUR_COMPTE_RESULTAT(FaPilier.ANNEXES, FaSectionType.FINANCIAL, "Annexe 1.2 Compte de résultat du payeur"),
    ANNEXE_LISTE_CLIENTS(FaPilier.ANNEXES, FaSectionType.IMAGE, "Annexe 2 Liste des clients"),
}
