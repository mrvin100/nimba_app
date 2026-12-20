package com.nimba.licensing

import com.nimba.licensing.internal.LicenceToken
import com.nimba.licensing.tool.main
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LicenceToolTest {
    @Test
    fun `the vendor creates a key pair, issues a licence and checks it`() {
        val dir = Files.createTempDirectory("nimba-licence").toFile()
        main(arrayOf("keygen", dir.path))
        val privateKey = dir.resolve("nimba-licence-private.key")
        val publicKey = dir.resolve("nimba-licence-public.key")
        assertTrue(privateKey.isFile && publicKey.isFile)

        val out = dir.resolve("client.nimba-licence")
        main(
            arrayOf(
                "issue",
                "--key",
                privateKey.path,
                "--holder",
                "Banque Exemple",
                "--from",
                "2027-01-01",
                "--until",
                "2027-12-31",
                "--users",
                "25",
                "--out",
                out.path,
            ),
        )
        main(arrayOf("show", "--public", publicKey.path, out.path))
        main(arrayOf())

        val key = LicenceToken.publicKey(publicKey.readText())
        val terms = LicenceToken.verify(out.readText(), key)
        assertEquals("Banque Exemple", terms.holder)
        assertEquals(25, terms.maxUsers)
        assertEquals(LocalDate.of(2027, 12, 31), terms.validUntil)

        fun issueFor(vararg period: String): LocalDate {
            val file = dir.resolve("periode.nimba-licence")
            main(
                arrayOf(
                    "issue",
                    "--key",
                    privateKey.path,
                    "--holder",
                    "Banque",
                    "--from",
                    "2027-01-01",
                    "--users",
                    "5",
                    "--out",
                    file.path,
                ) +
                    period,
            )
            return LicenceToken.verify(file.readText(), key).validUntil
        }
        assertEquals(LocalDate.of(2027, 6, 29), issueFor("--days", "180"))
        assertEquals(LocalDate.of(2027, 6, 30), issueFor("--months", "6"))
        dir.deleteRecursively()
    }
}
