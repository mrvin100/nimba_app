package com.nimba.supplier

import java.time.Instant
import java.util.UUID

/**
 * A supplier (concessionnaire) of leased equipment, entered once and reused
 * by every dossier that buys from it: the fiche d'analyse, the bon de
 * commande and the bon à livrer all print it from this record.
 */
data class SupplierInfo(
    val id: UUID,
    val raisonSociale: String,
    val formeJuridique: String?,
    val capitalSocial: String?,
    val siegeSocial: String?,
    val rccm: String?,
    val representantNom: String?,
    val representantFonction: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /**
     * « La société « X SARL » au capital GNF … dont le siège est situé à …,
     * immatriculée au Registre du Commerce, sous le numéro …, représentée aux
     * présentes par son Gérant statutaire, M. …, lequel agit en vertu des
     * pouvoirs à lui conférés à cet effet. » A detail not entered is left out
     * rather than printed as a placeholder.
     */
    fun legalDescription(): String =
        buildString {
            append("La société « $raisonSociale »")
            formeJuridique?.let { append(" $it") }
            capitalSocial?.let { append(" au capital de $it") }
            siegeSocial?.let { append(" dont le siège est situé à $it") }
            rccm?.let { append(", immatriculée au Registre du Commerce sous le numéro $it") }
            representantNom?.let { nom ->
                append(", représentée aux présentes par ")
                append(representantFonction?.let { "son $it, " } ?: "")
                append(nom)
                append(", lequel agit en vertu des pouvoirs à lui conférés à cet effet")
            }
            append(".")
        }
}

/** Creates or replaces a supplier's details (see [SupplierModuleApi]). */
data class SaveSupplierCommand(
    val raisonSociale: String,
    val formeJuridique: String? = null,
    val capitalSocial: String? = null,
    val siegeSocial: String? = null,
    val rccm: String? = null,
    val representantNom: String? = null,
    val representantFonction: String? = null,
)
