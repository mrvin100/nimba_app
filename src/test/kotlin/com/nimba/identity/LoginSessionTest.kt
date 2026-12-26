package com.nimba.identity

import com.nimba.TEST_PASSWORD
import com.nimba.TestcontainersConfiguration
import com.nimba.identity.internal.UserRepository
import com.nimba.seedMember
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.security.crypto.password.PasswordEncoder
import java.net.CookieManager
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/**
 * A login always ends on a session id of its own: a second person signing in on the
 * same browser, or anyone who knew the id from before, cannot share the new
 * authenticated session (session fixation).
 */
@Import(TestcontainersConfiguration::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["nimba.mail.enabled=false"],
)
class LoginSessionTest(
    @Autowired private val users: UserRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
    @Value("\${local.server.port}") private val port: Int,
) {
    @Test
    fun `logging in on a browser that already has a session gives a new session id`() {
        seedMember(users, passwordEncoder, "session-first@nimba.test", Department.DRI)
        seedMember(users, passwordEncoder, "session-second@nimba.test", Department.DCM)
        val cookies = CookieManager()
        val client = HttpClient.newBuilder().cookieHandler(cookies).build()

        assertEquals(200, login(client, "session-first@nimba.test"))
        val first = sessionId(cookies)
        assertEquals(200, login(client, "session-second@nimba.test"))
        val second = sessionId(cookies)

        assertNotEquals(first, second)
        val me = client.send(request("/auth/me").GET().build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(200, me.statusCode())
        kotlin.test.assertContains(me.body(), "session-second@nimba.test")
    }

    private fun login(
        client: HttpClient,
        email: String,
    ): Int =
        client
            .send(
                request("/auth/login")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("""{"email":"$email","password":"$TEST_PASSWORD"}"""))
                    .build(),
                HttpResponse.BodyHandlers.discarding(),
            ).statusCode()

    private fun sessionId(cookies: CookieManager): String =
        assertNotNull(
            cookies.cookieStore.cookies
                .firstOrNull { it.name == "NIMBASESSION" }
                ?.value,
            "no session cookie",
        )

    private fun request(path: String) = HttpRequest.newBuilder(URI("http://localhost:$port/api/v1$path"))
}
