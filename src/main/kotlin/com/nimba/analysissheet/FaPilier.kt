package com.nimba.analysissheet

/**
 * The Fiche d'analyse's top-level groups, rendered as one tab each, in the
 * exported document's order (the bank's December 2026 models). PILIER_2 opens on variant-specific sections (présentation du contrat
 * for AVEC_CONTRAT, analyse du marché for SANS_CONTRAT) then shares 2.6 to 2.10
 * (besoins, justificatifs, CEP, rentabilité, simulation). OBSERVATIONS holds the
 * analyst's answers to the DCM and comité observations; ANNEXES only exists for
 * SANS_CONTRAT and is printed only when filled.
 */
enum class FaPilier {
    COVER,
    PILIER_1,
    PILIER_2,
    PILIER_3,
    CONCLUSION,
    OBSERVATIONS,
    ANNEXES,
}
