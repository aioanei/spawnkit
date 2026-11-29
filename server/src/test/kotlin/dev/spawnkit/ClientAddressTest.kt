package dev.spawnkit

import dev.spawnkit.accounts.Accounts
import dev.spawnkit.accounts.CapturedMail
import dev.spawnkit.accounts.authRoutes
import dev.spawnkit.accounts.testDb
import dev.spawnkit.accounts.testPasswords
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.application.Application
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Per-address limits behind a reverse proxy (C11c deployment): `X-Forwarded-For` is believed only from the proxies in
 * `SPAWNKIT_TRUSTED_PROXIES`. The test host's own address is `localhost`.
 */
class ClientAddressTest {
    private fun Application.echo(trusted: Set<String>?) {
        trusted?.let { attributes.put(TrustedProxies, it) }
        routing { get("/whoami") { call.respondText(call.clientAddress()) } }
    }

    private fun address(
        trusted: Set<String>?,
        vararg forwarded: String,
    ): String {
        var answer = ""
        testApplication {
            application { echo(trusted) }
            answer = client.get("/whoami") { forwarded.forEach { header("X-Forwarded-For", it) } }.bodyAsText()
        }
        return answer
    }

    @Test
    fun theHeaderIsIgnoredUnlessTheRequestComesFromATrustedProxy() {
        assertEquals("localhost", address(null, "203.0.113.9"), "by default any client could send the header")
        assertEquals("localhost", address(setOf("10.0.0.1"), "203.0.113.9"), "another proxy is not believed")
    }

    @Test
    fun behindATrustedProxyTheAddressItSawIsUsed() {
        assertEquals("203.0.113.9", address(setOf("localhost"), "203.0.113.9"))
        // A client may send its own header; the proxy appends the address it saw, so read from the right.
        assertEquals("203.0.113.9", address(setOf("localhost"), "198.51.100.1, 203.0.113.9"))
        assertEquals("203.0.113.9", address(setOf("localhost", "10.0.0.2"), "198.51.100.1", "203.0.113.9, 10.0.0.2"))
        assertEquals("localhost", address(setOf("localhost")), "no header: the proxy itself")
    }

    @Test
    fun signInLimitsCountEachClientBehindTheProxySeparately() =
        testApplication {
            val accounts = Accounts(testDb(), CapturedMail(), testPasswords())
            application {
                attributes.put(TrustedProxies, setOf("localhost"))
                authRoutes(accounts)
            }

            suspend fun signIn(
                from: String,
                email: String,
            ) = client
                .post("/api/auth/sign-in") {
                    header("X-Forwarded-For", from)
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"$email","password":"wrong password"}""")
                }.status
            // Ten failures from one client, each with a different email so the per-email limit does not apply.
            repeat(10) { assertEquals(HttpStatusCode.Unauthorized, signIn("203.0.113.9", "user$it@example.com")) }
            assertEquals(HttpStatusCode.TooManyRequests, signIn("203.0.113.9", "another@example.com"))
            assertEquals(HttpStatusCode.Unauthorized, signIn("198.51.100.7", "another@example.com"), "a different client is not blocked")
        }
}
