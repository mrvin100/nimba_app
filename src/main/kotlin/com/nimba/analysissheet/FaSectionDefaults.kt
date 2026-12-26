package com.nimba.analysissheet

/**
 * Default content served for sections that come prefilled instead of empty —
 * the generic leasing risk grid of 3.2 and the usual conditions d'acquisition,
 * both taken from the bank's December 2026 models with the client-specific
 * wording removed. Returned as [FaSectionInfo.defaultContentJson] so the
 * frontend editor seeds from it and the export prints it when the analyst never
 * touched the section — one source for both, same shape the editor saves.
 */
object FaSectionDefaults {
    // language=json
    private val RISQUES_LEASING =
        """
        {"rows":[
        {"zone": "Sur la connaissance du client", "identification": "Compétences de l'équipe dirigeante dans le secteur", "mitigation": "Suivi régulier de l'exploitation et des performances de l'entreprise par la Banque."},
        {"zone": "", "identification": "Expérience de l'entreprise dans le secteur d'activité", "mitigation": "Suivi de l'exécution effective du contrat, des volumes réalisés et des règlements domiciliés dans nos livres."},
        {"zone": "", "identification": "État actuel de la logistique dans l'activité", "mitigation": "Vérification physique des équipements existants, de leur état technique et de leur disponibilité avant le déblocage des fonds."},
        {"zone": "", "identification": "Cohérence de la situation financière", "mitigation": "Justificatifs des dettes significatives et cohérence des états financiers avec les flux d'exploitation constatés."},
        {"zone": "", "identification": "Solvabilité de l'entreprise au regard de sa situation financière", "mitigation": "Domiciliation des recettes dans nos livres, suivi des encaissements et constitution des garanties prévues."},
        {"zone": "La maîtrise de l'objet du financement", "identification": "Sur la cohérence du besoin de financement", "mitigation": "Validation du coût définitif des équipements, de l'assurance et du tracking avant la mise en place ; paiement sur factures définitives."},
        {"zone": "", "identification": "Sur la question du marché secondaire", "mitigation": "Cartes grises au nom de la Banque, assurance tous risques et dispositif de géolocalisation sur les équipements financés."},
        {"zone": "", "identification": "Sur la maîtrise du plan de maintenance", "mitigation": "Programme d'entretien préventif, respect des échéances de maintenance et conservation des justificatifs d'entretien."},
        {"zone": "", "identification": "De la maîtrise du fournisseur et des pièces de rechange", "mitigation": "Vérification du fournisseur, des factures, des garanties constructeur et de la disponibilité des pièces ; préférence pour un fournisseur avec service après-vente en Guinée."},
        {"zone": "La maîtrise du cash", "identification": "Du contrôle de la source de remboursement", "mitigation": "Domiciliation irrévocable des paiements du contrat dans les livres d'AFBG et suivi régulier des factures et des règlements."},
        {"zone": "", "identification": "De la CAF de l'entreprise sur la durée du financement", "mitigation": "Suivi périodique de la CAF et des flux de trésorerie, confrontés aux prévisions, pour s'assurer de la couverture des loyers."},
        {"zone": "", "identification": "De l'existence d'une garantie complémentaire", "mitigation": "Constitution effective des garanties prévues, vérifiée avant le déblocage des fonds."}
        ]}
        """.trimIndent()

    private val CONDITIONS_ACQUISITION =
        listOf(
            "L'établissement des bons de commande et à livrer ;",
            "La signature du contrat de cession ;",
            "Le paiement de la totalité de la facture.",
        ).joinToString("\n")

    fun defaultContentFor(key: FaSectionKey): String? =
        when (key) {
            FaSectionKey.PILIER3_RISQUES -> RISQUES_LEASING
            FaSectionKey.CONCLUSION_CONDITIONS_ACQUISITION -> CONDITIONS_ACQUISITION
            else -> null
        }
}
