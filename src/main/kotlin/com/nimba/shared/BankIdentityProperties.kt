package com.nimba.shared

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * The bank's legal identity, printed in the body of the cautions and
 * attestations. Kept in one place (and overridable per deployment under
 * `nimba.bank`) so a change of capital or registration is made once, not in
 * every document.
 */
@ConfigurationProperties("nimba.bank")
data class BankIdentityProperties(
    val legalName: String = "Afriland First Bank Guinée S.A.",
    val capital: String = "GNF 200 000 000 000",
    val headOffice: String = "Almamya - Commune de Kaloum, B.P. : 343, Conakry - République de Guinée",
    val bankListNumber: String = "021",
    val rccm: String = "GC–KAL/040.445A/2012 du 17 Mai 2012",
) {
    /**
     * Everything the models write between the capital and the signatories:
     * « , dont le Siège Social est à …, inscrite sur la liste … sous le numéro
     * 021 et immatriculée … sous le numéro GC–KAL/040.445A/2012 du 17 Mai 2012 ».
     */
    fun registrationClause(): String =
        ", dont le Siège Social est à $headOffice, inscrite sur la liste des banques et établissements financiers " +
            "sous le numéro $bankListNumber et immatriculée au Registre de Commerce et du Crédit Mobilier de Conakry " +
            "sous le numéro $rccm"
}
