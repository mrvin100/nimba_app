package com.nimba.licensing

import com.nimba.TestcontainersConfiguration
import com.nimba.identity.AccountStatus
import com.nimba.identity.internal.User
import com.nimba.identity.internal.UserRepository
import com.nimba.licensing.internal.LicenceState
import com.nimba.licensing.internal.LicenceStateRepository
import org.junit.jupiter.api.AfterEach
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
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.test.assertContains
import kotlin.test.assertEquals

@Import(TestcontainersConfiguration::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["nimba.mail.enabled=false", "nimba.licence.public-key=$TEST_PUBLIC_KEY"],
)
class LicenceEndpointTest(
    @Autowired private val users: UserRepository,
    @Autowired private val states: LicenceStateRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
    @Value("\${local.server.port}") private val port: Int,
) {
    private val adminEmail = "licence-admin@nimba.test"
    private val memberEmail = "licence-member@nimba.test"

    private fun seed(
        email: String,
        admin: Boolean,
    ) {
        if (users.findByEmail(email) != null) return
        users.saveAndFlush(
            User("Test $email", email, requireNotNull(passwordEncoder.encode("Pass-Word"))).apply { platformAdmin = admin },
        )
    }

    private fun clientFor(email: String): HttpClient {
        val client = HttpClient.newBuilder().cookieHandler(CookieManager()).build()
        val login =
            client.send(
                req("/api/v1/auth/login")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("""{"email":"$email","password":"Pass-Word"}"""))
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
        assertEquals(200, login.statusCode(), login.body())
        return client
    }

    private fun req(path: String) = HttpRequest.newBuilder(URI("http://localhost:$port$path"))

    private fun HttpClient.get(path: String) = send(req(path).GET().build(), HttpResponse.BodyHandlers.ofString())

    private fun HttpClient.install(token: String) =
        send(
            req("/api/v1/admin/licence")
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("""{"token":"$token"}"""))
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    private fun HttpClient.createUser() =
        send(
            req("/api/v1/admin/users")
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        """{"fullName":"Compte licence","email":"licence-${UUID.randomUUID()}@nimba.test",
                           "admin":false,"memberships":[{"department":"DRI","role":"MEMBER"}]}""",
                    ),
                ).build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    private fun setState(
        startedDaysAgo: Long,
        token: String? = null,
    ) {
        val state = states.findById(LicenceState.SINGLETON_ID).orElseThrow()
        val started = Instant.now().minus(startedDaysAgo, ChronoUnit.DAYS)
        states.delete(state)
        states.flush()
        states.saveAndFlush(LicenceState(firstStartedAt = started, lastSeenAt = started, token = token))
    }

    @AfterEach
    fun reset() = setState(startedDaysAgo = 0)

    @Test
    fun `a new installation is in trial, and an administrator installs a licence`() {
        seed(adminEmail, admin = true)
        seed(memberEmail, admin = false)
        val admin = clientFor(adminEmail)
        val member = clientFor(memberEmail)

        val trial = member.get("/api/v1/licence")
        assertEquals(200, trial.statusCode())
        assertContains(trial.body(), "\"mode\":\"TRIAL\"")

        assertEquals(403, member.install(testLicence()).statusCode())
        val installed = admin.install(testLicence(holder = "Afriland First Bank Guinée", users = 40))
        assertEquals(200, installed.statusCode(), installed.body())
        assertContains(installed.body(), "\"mode\":\"ACTIVE\"")
        assertContains(member.get("/api/v1/licence").body(), "Afriland First Bank Guinée")
    }

    @Test
    fun `a forged, ended or not yet started licence is refused with a reason`() {
        seed(adminEmail, admin = true)
        val admin = clientFor(adminEmail)

        val forged = admin.install(testLicence().replaceFirst("A", "B"))
        assertEquals(400, forged.statusCode())
        val ended = admin.install(testLicence(from = LocalDate.now().minusYears(2), until = LocalDate.now().minusYears(1)))
        assertEquals(400, ended.statusCode())
        assertContains(ended.body(), "a pris fin")
        val later = admin.install(testLicence(from = LocalDate.now().plusDays(10)))
        assertEquals(400, later.statusCode())
        assertContains(later.body(), "installez-la à partir de cette date")
    }

    @Test
    fun `no account becomes active beyond the licence's ceiling`() {
        seed(adminEmail, admin = true)
        val admin = clientFor(adminEmail)
        val active = users.countByStatus(AccountStatus.ACTIVE).toInt()
        assertEquals(200, admin.install(testLicence(users = active)).statusCode())

        val refused = admin.createUser()
        assertEquals(403, refused.statusCode())
        assertContains(refused.body(), "permet $active comptes actifs")

        assertEquals(200, admin.install(testLicence(users = active + 1)).statusCode())
        assertEquals(201, admin.createUser().statusCode())
    }

    @Test
    fun `once the trial is over Nimba reads but refuses changes, until a licence is installed`() {
        seed(adminEmail, admin = true)
        val admin = clientFor(adminEmail)
        setState(startedDaysAgo = 40)

        val status = admin.get("/api/v1/licence")
        assertContains(status.body(), "\"readOnly\":true")
        assertEquals(200, admin.get("/api/v1/admin/users").statusCode())
        val refused = admin.createUser()
        assertEquals(403, refused.statusCode())
        assertContains(refused.body(), "licence.read-only")
        assertContains(refused.body(), "lecture seule")

        assertEquals(200, admin.install(testLicence()).statusCode())
        assertEquals(201, admin.createUser().statusCode())
    }
}
