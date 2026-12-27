package com.nimba.leasingorder

/**
 * The two letters the bank sends the supplier once the leasing is granted:
 * the bon de commande (the order) and the bon à livrer (the go-ahead to
 * deliver the equipment to the client). [path] is the kind's URL segment.
 */
enum class LeasingOrderKind(
    val path: String,
    val title: String,
) {
    BON_COMMANDE("commande", "Bon de commande"),
    BON_A_LIVRER("livraison", "Bon à livrer"),
    ;

    companion object {
        fun fromPath(path: String): LeasingOrderKind? = entries.firstOrNull { it.path == path }
    }
}
