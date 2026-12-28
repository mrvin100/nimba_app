package com.nimba.shared.security

import com.nimba.TEST_PASSWORD
import com.nimba.TestcontainersConfiguration
import com.nimba.identity.Department
import com.nimba.identity.DepartmentRole
import com.nimba.identity.internal.UserRepository
import com.nimba.seedMember
import com.nimba.seedPlatformAdmin
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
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
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Who may reach which part of the API, checked role by role against
 * [SecurityConfig]'s URL rules. One representative endpoint per rule; an allowed
 * caller may still get 400 or 404 (the ids are random, the bodies empty): what
 * matters is that the security layer let it through (no 401, no 403), and that
 * every other role is refused with 403 and an anonymous caller with 401.
 */
@Import(TestcontainersConfiguration::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["nimba.mail.enabled=false", "auth.login-rate-limit.max-attempts=1000"],
)
class RoleAccessMatrixTest(
    @Autowired private val users: UserRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
    @Value("\${local.server.port}") private val port: Int,
) {
    private enum class Actor { DRI, DRI_MANAGER, DCM, DCM_MANAGER, DRC, COMITE, ADMIN }

    private data class Endpoint(
        val method: String,
        val path: String,
        val allowed: Set<Actor>,
        val body: String = "{}",
    )

    private val id = UUID.randomUUID()

    private val reviewers = setOf(Actor.DRI, Actor.DRI_MANAGER, Actor.DCM, Actor.DCM_MANAGER, Actor.DRC, Actor.COMITE)
    private val dri = setOf(Actor.DRI, Actor.DRI_MANAGER)
    private val dcm = setOf(Actor.DCM, Actor.DCM_MANAGER)

    private val endpoints =
        listOf(
            Endpoint("GET", "/credit-cases", reviewers),
            Endpoint("POST", "/credit-cases", dri),
            Endpoint("POST", "/credit-cases/$id/drc-scores", setOf(Actor.DRC)),
            Endpoint("POST", "/credit-cases/$id/pv", dcm),
            Endpoint("POST", "/credit-cases/$id/notification", dcm),
            Endpoint("PUT", "/credit-cases/$id/details-financement", dri),
            Endpoint("PUT", "/credit-cases/$id/bons/commande", dcm),
            Endpoint("GET", "/suppliers", dri + dcm),
            Endpoint("GET", "/credit-cases/$id/suivi", reviewers),
            Endpoint("POST", "/credit-cases/$id/suivi/pieces", dri, """{"label":"Pièce"}"""),
            Endpoint("POST", "/credit-cases/$id/suivi/signe", dri),
            Endpoint("POST", "/credit-cases/$id/suivi/mise-en-place", dcm, """{"date":"2026-01-02"}"""),
            Endpoint("POST", "/credit-cases/$id/suivi/cloture", dcm, """{"date":"2026-01-02","note":"Soldé"}"""),
            Endpoint("DELETE", "/credit-cases/$id", setOf(Actor.ADMIN)),
            Endpoint("GET", "/caution-dossiers", dcm),
            Endpoint("POST", "/cautions/$id/finalize", setOf(Actor.DCM_MANAGER)),
            Endpoint("GET", "/clients", dri + dcm),
            Endpoint("PUT", "/clients/$id/matricule", setOf(Actor.DRI_MANAGER, Actor.DCM_MANAGER), """{"matricule":"M-1"}"""),
            Endpoint("GET", "/admin/stats/users", setOf(Actor.ADMIN)),
            Endpoint("GET", "/admin/users", setOf(Actor.ADMIN)),
        )

    @TestFactory
    fun `each role reaches only its own part of the API`(): List<DynamicTest> {
        val clients = Actor.entries.associateWith { login(it) }
        return endpoints.flatMap { endpoint ->
            Actor.entries.map { actor ->
                val expectAllowed = actor in endpoint.allowed
                DynamicTest.dynamicTest("${endpoint.method} ${endpoint.path} as $actor → ${if (expectAllowed) "allowed" else "403"}") {
                    val status = call(clients.getValue(actor), endpoint)
                    if (expectAllowed) {
                        assertTrue(status != 401 && status != 403, "expected the call through, got $status")
                    } else {
                        assertEquals(403, status)
                    }
                }
            } +
                DynamicTest.dynamicTest("${endpoint.method} ${endpoint.path} without a session → 401") {
                    assertEquals(401, call(HttpClient.newHttpClient(), endpoint))
                }
        }
    }

    private fun login(actor: Actor): HttpClient {
        val email = "matrix-${actor.name.lowercase()}@nimba.test"
        when (actor) {
            Actor.DRI -> seedMember(users, passwordEncoder, email, Department.DRI)
            Actor.DRI_MANAGER -> seedMember(users, passwordEncoder, email, Department.DRI, DepartmentRole.MANAGER)
            Actor.DCM -> seedMember(users, passwordEncoder, email, Department.DCM)
            Actor.DCM_MANAGER -> seedMember(users, passwordEncoder, email, Department.DCM, DepartmentRole.MANAGER)
            Actor.DRC -> seedMember(users, passwordEncoder, email, Department.DRC)
            Actor.COMITE -> seedMember(users, passwordEncoder, email, Department.COMITE)
            Actor.ADMIN -> seedPlatformAdmin(users, passwordEncoder, email)
        }
        val client = HttpClient.newBuilder().cookieHandler(CookieManager()).build()
        val response =
            client.send(
                request("/auth/login")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("""{"email":"$email","password":"$TEST_PASSWORD"}"""))
                    .build(),
                HttpResponse.BodyHandlers.discarding(),
            )
        assertEquals(200, response.statusCode(), "login as $actor")
        return client
    }

    private fun call(
        client: HttpClient,
        endpoint: Endpoint,
    ): Int {
        val body =
            if (endpoint.method == "GET" || endpoint.method == "DELETE") {
                HttpRequest.BodyPublishers.noBody()
            } else {
                HttpRequest.BodyPublishers.ofString(endpoint.body)
            }
        val request =
            request(endpoint.path)
                .header("Content-Type", "application/json")
                .method(endpoint.method, body)
                .build()
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
    }

    private fun request(path: String) = HttpRequest.newBuilder(URI("http://localhost:$port/api/v1$path"))
}
