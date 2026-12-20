package com.nimba.licensing.tool

import com.nimba.licensing.internal.LicenceTerms
import com.nimba.licensing.internal.LicenceToken
import java.io.File
import java.security.KeyPairGenerator
import java.time.LocalDate
import java.util.Base64
import java.util.UUID
import kotlin.system.exitProcess

/**
 * The vendor's tool for licences, run with `./gradlew licenceTool --args="…"`:
 *
 * - `keygen <folder>`: creates the key pair once. The private key file stays with
 *   the vendor; the public key goes into `nimba.licence.public-key`.
 * - `issue --key <private key file> --holder <name> (or --holder-file <file>) --from <yyyy-mm-dd>
 *   (--until <yyyy-mm-dd> | --days <n> | --months <n>) --users <n> [--out <file>]`: signs a licence and writes
 *   it (default `<holder>-<until>.nimba-licence`) for the client's administrator.
 * - `show --public <public key file or text> <licence file>`: checks a licence.
 */
fun main(args: Array<String>) {
    try {
        when (args.firstOrNull()) {
            "keygen" -> keygen(File(args.getOrElse(1) { "." }))
            "issue" -> issue(options(args.drop(1)))
            "show" -> show(options(args.drop(1)))
            else -> usage()
        }
    } catch (ex: IllegalArgumentException) {
        System.err.println(ex.message)
        exitProcess(1)
    }
}

private fun keygen(folder: File) {
    folder.mkdirs()
    val privateFile = File(folder, "nimba-licence-private.key")
    val publicFile = File(folder, "nimba-licence-public.key")
    require(!privateFile.exists()) { "${privateFile.path} existe déjà : il ne faut pas le remplacer." }
    val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    val encoder = Base64.getEncoder()
    privateFile.writeText(encoder.encodeToString(pair.private.encoded) + "\n")
    privateFile.setReadable(false, false)
    privateFile.setReadable(true, true)
    publicFile.writeText(encoder.encodeToString(pair.public.encoded) + "\n")
    println("Clé privée : ${privateFile.path} (à garder secrète, en lieu sûr, avec une copie de secours)")
    println("Clé publique : ${publicFile.path}")
    println("nimba.licence.public-key = ${encoder.encodeToString(pair.public.encoded)}")
}

private fun issue(options: Map<String, String>) {
    val key = LicenceToken.privateKey(File(options.required("key")).readText())
    val from = LocalDate.parse(options.required("from"))
    val terms =
        LicenceTerms(
            id = UUID.randomUUID(),
            holder = holder(options),
            issuedOn = LocalDate.now(),
            validFrom = from,
            validUntil = until(from, options),
            maxUsers = options.required("users").toIntOrNull() ?: throw IllegalArgumentException("--users attend un nombre."),
        )
    val token = LicenceToken.sign(terms, key)
    val slug =
        terms.holder
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
    val out = File(options["out"] ?: "$slug-${terms.validUntil}.nimba-licence")
    out.writeText(token + "\n")
    println("Licence ${terms.id} pour ${terms.holder}, du ${terms.validFrom} au ${terms.validUntil}, ${terms.maxUsers} comptes actifs")
    println("Fichier : ${out.path}")
}

/**
 * The last day covered: `--until` gives it, `--days 180` covers 180 days from
 * `--from` included, `--months 6` six months (the day before the same date).
 */
private fun until(
    from: LocalDate,
    options: Map<String, String>,
): LocalDate {
    val given = listOf("until", "days", "months").filter { it in options }
    require(given.size == 1) { "Donnez la fin avec une seule option : --until, --days ou --months." }

    fun count(name: String) =
        options.getValue(name).toLongOrNull()?.takeIf { it > 0 } ?: throw IllegalArgumentException("--$name attend un nombre positif.")
    return when (given.single()) {
        "days" -> from.plusDays(count("days") - 1)
        "months" -> from.plusMonths(count("months")).minusDays(1)
        else -> LocalDate.parse(options.getValue("until"))
    }
}

/**
 * The establishment's name, from `--holder` or, when the terminal cannot pass
 * accented letters, from a UTF-8 text file given with `--holder-file`.
 */
private fun holder(options: Map<String, String>): String {
    val name = options["holder-file"]?.let { File(it).readText(Charsets.UTF_8).trim() } ?: options.required("holder")
    require('\uFFFD' !in name) {
        "Le nom du titulaire contient des caractères illisibles : mettez-le dans un fichier texte UTF-8 et passez --holder-file."
    }
    return name
}

private fun show(options: Map<String, String>) {
    val public = options.required("public").let { if (File(it).isFile) File(it).readText() else it }
    val file = options.required("licence")
    val terms = LicenceToken.verify(File(file).readText(), LicenceToken.publicKey(public))
    println("Licence valable : $terms")
}

private fun options(args: List<String>): Map<String, String> {
    val result = mutableMapOf<String, String>()
    var index = 0
    while (index < args.size) {
        val arg = args[index]
        if (arg.startsWith("--")) {
            result[arg.removePrefix("--")] = args.getOrNull(index + 1) ?: throw IllegalArgumentException("$arg attend une valeur.")
            index += 2
        } else {
            result["licence"] = arg
            index++
        }
    }
    return result
}

private fun Map<String, String>.required(name: String): String = this[name] ?: throw IllegalArgumentException("--$name est obligatoire.")

private fun usage() {
    println(
        """
        keygen <dossier>
        issue --key <clé privée> --holder <établissement> (ou --holder-file <fichier>) --from <aaaa-mm-jj> (--until <aaaa-mm-jj> | --days <n> | --months <n>) --users <n> [--out <fichier>]
        show --public <clé publique> <fichier licence>
        """.trimIndent(),
    )
}
