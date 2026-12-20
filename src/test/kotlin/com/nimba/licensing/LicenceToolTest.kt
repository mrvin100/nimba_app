package com.nimba.licensing

import com.nimba.licensing.internal.LicenceToken
import com.nimba.licensing.tool.main
import org.junit.jupiter.api.Test
import java.nio.file.Files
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

        val terms = LicenceToken.verify(out.readText(), LicenceToken.publicKey(publicKey.readText()))
        assertEquals("Banque Exemple", terms.holder)
        assertEquals(25, terms.maxUsers)
        dir.deleteRecursively()
    }
}
