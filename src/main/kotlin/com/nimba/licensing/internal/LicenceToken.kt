package com.nimba.licensing.internal

import java.security.KeyFactory
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Base64
import java.util.UUID

/** What a licence grants: who holds it, for which dates, and how many active accounts. */
data class LicenceTerms(
    val id: UUID,
    val holder: String,
    val issuedOn: LocalDate,
    val validFrom: LocalDate,
    val validUntil: LocalDate,
    val maxUsers: Int,
)

class InvalidLicenceException(
    message: String,
) : RuntimeException(message)

/**
 * A licence is `<payload>.<signature>`, both base64url: the payload is a small
 * `key=value` text (one per line, so the vendor tool needs no JSON library and
 * the file stays readable), the signature an Ed25519 signature of the payload
 * bytes by the vendor's private key. Whitespace around and inside the token is
 * ignored so a licence pasted from an e-mail still reads.
 */
object LicenceToken {
    private const val VERSION = "1"
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun sign(
        terms: LicenceTerms,
        privateKey: PrivateKey,
    ): String {
        require(terms.holder.isNotBlank() && '\n' !in terms.holder) { "Le titulaire est obligatoire, sur une ligne." }
        require(terms.maxUsers > 0) { "Le nombre d'utilisateurs doit être positif." }
        require(!terms.validUntil.isBefore(terms.validFrom)) { "La fin doit suivre le début." }
        val payload =
            listOf(
                "version=$VERSION",
                "id=${terms.id}",
                "holder=${terms.holder.trim()}",
                "issuedOn=${terms.issuedOn}",
                "validFrom=${terms.validFrom}",
                "validUntil=${terms.validUntil}",
                "maxUsers=${terms.maxUsers}",
            ).joinToString("\n").toByteArray(Charsets.UTF_8)
        val signature = Signature.getInstance("Ed25519").apply { initSign(privateKey) }
        signature.update(payload)
        return encoder.encodeToString(payload) + "." + encoder.encodeToString(signature.sign())
    }

    fun verify(
        token: String,
        publicKey: PublicKey,
    ): LicenceTerms {
        val compact = token.filterNot { it.isWhitespace() }
        val parts = compact.split('.')
        if (parts.size != 2) throw InvalidLicenceException("Ce texte n'est pas une licence Nimba.")
        val (payload, signatureBytes) =
            try {
                decoder.decode(parts[0]) to decoder.decode(parts[1])
            } catch (_: IllegalArgumentException) {
                throw InvalidLicenceException("Ce texte n'est pas une licence Nimba.")
            }
        val signature = Signature.getInstance("Ed25519").apply { initVerify(publicKey) }
        signature.update(payload)
        val valid =
            try {
                signature.verify(signatureBytes)
            } catch (_: java.security.SignatureException) {
                false
            }
        if (!valid) throw InvalidLicenceException("La signature de cette licence n'est pas valable.")
        return parse(String(payload, Charsets.UTF_8))
    }

    private fun parse(payload: String): LicenceTerms {
        val fields =
            payload.lines().filter { it.isNotBlank() }.associate {
                val (key, value) = it.split('=', limit = 2).let { pair -> pair[0] to pair.getOrElse(1) { "" } }
                key to value
            }
        if (fields["version"] != VERSION) throw InvalidLicenceException("Cette version de licence n'est pas reconnue.")
        return try {
            LicenceTerms(
                id = UUID.fromString(fields.getValue("id")),
                holder = fields.getValue("holder"),
                issuedOn = LocalDate.parse(fields.getValue("issuedOn")),
                validFrom = LocalDate.parse(fields.getValue("validFrom")),
                validUntil = LocalDate.parse(fields.getValue("validUntil")),
                maxUsers = fields.getValue("maxUsers").toInt(),
            )
        } catch (_: NoSuchElementException) {
            throw InvalidLicenceException("Cette licence est incomplète.")
        } catch (_: DateTimeParseException) {
            throw InvalidLicenceException("Cette licence est illisible.")
        } catch (_: IllegalArgumentException) {
            throw InvalidLicenceException("Cette licence est illisible.")
        }
    }

    fun publicKey(base64: String): PublicKey =
        KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(base64.trim())))

    fun privateKey(base64: String): PrivateKey =
        KeyFactory.getInstance("Ed25519").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64.trim())))
}
