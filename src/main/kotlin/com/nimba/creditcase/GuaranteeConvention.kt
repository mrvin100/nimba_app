package com.nimba.creditcase

/**
 * How the guarantees still to be collected are formalized, printed ahead of
 * their list on the fiche d'analyse and on the notification de financement
 * (« Convention sous seing privé avec : »). Entered once on the dossier and
 * reused by every document that needs it.
 */
enum class GuaranteeConvention(
    val label: String,
) {
    SOUS_SEING_PRIVE("Convention sous seing privé"),
    NOTARIEE("Convention notariée"),
}
