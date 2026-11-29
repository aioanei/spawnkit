package dev.spawnkit.accounts

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sign in with Google (C11c): ID tokens verified against Google's keys, with a fake key set and issuer. */
class GoogleSignInTest {
    private val now = 1_800_000_000_000L
    private val google = generate()
    private val other = generate()
    private val keys = GoogleKeys { if (it == "k1") google.public else null }
    private val verifier = GoogleSignIn(listOf("web-client", "android-client"), keys) { now }

    private fun generate(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private fun b64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun token(
        claims: Map<String, JsonElement> = emptyMap(),
        signer: KeyPair = google,
        alg: String = "RS256",
        kid: String = "k1",
    ): String {
        val base =
            mapOf(
                "iss" to JsonPrimitive("https://accounts.google.com"),
                "aud" to JsonPrimitive("android-client"),
                "sub" to JsonPrimitive("1234567890"),
                "email" to JsonPrimitive("Ada@Example.com"),
                "email_verified" to JsonPrimitive(true),
                "name" to JsonPrimitive("Ada Lovelace"),
                "iat" to JsonPrimitive(now / 1000 - 10),
                "exp" to JsonPrimitive(now / 1000 + 3_600),
            )
        val header = b64(JsonObject(mapOf("alg" to JsonPrimitive(alg), "kid" to JsonPrimitive(kid))).toString().encodeToByteArray())
        val payload = b64(JsonObject(base + claims).toString().encodeToByteArray())
        val signature =
            Signature.getInstance("SHA256withRSA").run {
                initSign(signer.private)
                update("$header.$payload".encodeToByteArray())
                sign()
            }
        return "$header.$payload.${b64(signature)}"
    }

    @Test
    fun aValidTokenGivesTheVerifiedIdentity() {
        assertEquals(GoogleIdentity("1234567890", "ada@example.com", "Ada Lovelace"), verifier.verify(token()))
        assertNotNull(verifier.verify(token(mapOf("aud" to JsonArray(listOf(JsonPrimitive("someone"), JsonPrimitive("web-client")))))))
        assertNotNull(verifier.verify(token(mapOf("iss" to JsonPrimitive("accounts.google.com")))))
        assertEquals("web-client", verifier.clientId, "the first client ID is the one clients use")
    }

    @Test
    fun anythingElseIsRefused() {
        val refused =
            mapOf(
                "another app's token" to token(mapOf("aud" to JsonPrimitive("another-app"))),
                "another issuer" to token(mapOf("iss" to JsonPrimitive("https://evil.example.com"))),
                "expired" to token(mapOf("exp" to JsonPrimitive(now / 1000 - 120))),
                "issued in the future" to token(mapOf("iat" to JsonPrimitive(now / 1000 + 600))),
                "unverified email" to token(mapOf("email_verified" to JsonPrimitive(false))),
                "signed by another key" to token(signer = other),
                "unknown key" to token(kid = "k2"),
                "unsigned" to token(alg = "none"),
                "tampered" to
                    token().split('.').let { (h, _, s) -> "$h.${b64("""{"sub":"1","aud":"web-client"}""".encodeToByteArray())}.$s" },
                "not a token" to "not.a.token",
            )
        for ((why, value) in refused) assertNull(verifier.verify(value), why)
    }

    @Test
    fun googlesKeysAreReadFromItsKeySetAndCachedAsLongAsItSays() {
        val public = google.public as RSAPublicKey
        val jwks =
            """{"keys":[{"kty":"RSA","kid":"k1","alg":"RS256","n":"${b64(
                public.modulus
                    .toByteArray()
                    .dropWhile { it == 0.toByte() }
                    .toByteArray(),
            )}","e":"${b64(public.publicExponent.toByteArray())}"}]}"""
        var clock = 0L
        var fetches = 0
        val certs =
            GoogleCerts(clock = { clock }) {
                fetches++
                jwks to 300L
            }
        assertEquals(google.public, certs.key("k1"))
        assertNotNull(GoogleSignIn(listOf("android-client"), certs) { now }.verify(token()), "a real key set verifies the token")
        clock += 100_000
        assertNull(certs.key("k9"))
        assertEquals(2, fetches, "an unknown key refreshes the set once")
        assertNull(certs.key("k9"))
        assertEquals(2, fetches, "but not more than once a minute")
        clock += 250_000
        certs.key("k1")
        assertEquals(2, fetches, "the refresh for k9 renewed the set until 400 s")
        clock += 60_000
        certs.key("k1")
        assertEquals(3, fetches, "after max-age the set is fetched again")
    }

    private fun routes(
        configured: Boolean = true,
        block: suspend ApplicationTestBuilder.(Accounts, CapturedMail) -> Unit,
    ) = testApplication {
        val mail = CapturedMail()
        val accounts = Accounts(testDb(), mail, testPasswords(), clock = { now })
        application { authRoutes(accounts, google = if (configured) verifier else null) }
        block(accounts, mail)
    }

    private suspend fun ApplicationTestBuilder.google(
        idToken: String,
        path: String = "/api/auth/google",
        bearer: String? = null,
    ): HttpResponse =
        client.post(path) {
            bearer?.let { bearerAuth(it) }
            contentType(ContentType.Application.Json)
            setBody("""{"idToken":"$idToken"}""")
        }

    private suspend fun HttpResponse.json() = Json.parseToJsonElement(bodyAsText()).jsonObject

    @Test
    fun aNewGoogleUserGetsAnAccountAndSignsInToItAgain() =
        routes { _, _ ->
            val first = google(token()).json()
            val account = first["account"]!!.jsonObject
            assertEquals("Ada Lovelace", account["displayName"]!!.jsonPrimitive.content)
            assertEquals("ada@example.com", account["email"]!!.jsonPrimitive.content)
            val again = google(token()).json()
            assertEquals(account["id"]!!.jsonPrimitive.long, again["account"]!!.jsonObject["id"]!!.jsonPrimitive.long)
            assertNotEquals(first["token"], again["token"], "each sign-in is its own session")
            assertEquals(HttpStatusCode.Unauthorized, google(token(signer = other)).status)
        }

    @Test
    fun aVerifiedEmailAccountIsNeverMergedButCanLinkGoogle() =
        routes { accounts, mail ->
            accounts.register("ada@example.com", "correct horse", "Ada")
            accounts.verify("ada@example.com", mail.lastCode("ada@example.com"))

            val refused = google(token())
            assertEquals(HttpStatusCode.Unauthorized, refused.status)
            assertTrue("Sign in with your password" in refused.bodyAsText())

            val session = (accounts.signIn("ada@example.com", "correct horse", "test") as AuthResult.SignedIn)
            assertEquals(HttpStatusCode.OK, google(token(), "/api/me/google", session.token).status)
            val signedIn = google(token()).json()
            assertEquals(
                session.account.id,
                signedIn["account"]!!.jsonObject["id"]!!.jsonPrimitive.long,
                "Google now opens the same account",
            )
        }

    @Test
    fun anUnverifiedRegistrationDoesNotBlockTheEmailsOwner() =
        routes { accounts, _ ->
            accounts.register("ada@example.com", "someone else", "Not Ada")
            assertEquals(HttpStatusCode.OK, google(token()).status)
        }

    @Test
    fun aGoogleAccountLinksToOneSpawnKitAccountOnly() =
        routes { accounts, mail ->
            google(token())
            accounts.register("bob@example.com", "correct horse", "Bob")
            accounts.verify("bob@example.com", mail.lastCode("bob@example.com"))
            val bob = (accounts.signIn("bob@example.com", "correct horse", "test") as AuthResult.SignedIn).token
            val taken = google(token(), "/api/me/google", bob)
            assertEquals(HttpStatusCode.Conflict, taken.status)
            assertEquals(HttpStatusCode.Unauthorized, google(token(), "/api/me/google").status, "linking needs sign-in")
        }

    @Test
    fun withoutClientIdsGoogleSignInIsUnavailable() =
        routes(configured = false) { _, _ ->
            val answer = google(token())
            assertEquals(HttpStatusCode.ServiceUnavailable, answer.status)
            assertEquals("Google sign-in is not set up on this server.", answer.json()["error"]!!.jsonPrimitive.content)
        }
}
