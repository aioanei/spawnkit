package dev.spawnkit

import dev.spawnkit.accounts.Accounts
import dev.spawnkit.accounts.CapturedMail
import dev.spawnkit.accounts.testDb
import dev.spawnkit.accounts.testPasswords
import dev.spawnkit.editing.GamePackage
import dev.spawnkit.editing.GamePackageCodec
import dev.spawnkit.editing.Project
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The Arcade page (C11c): the games list, sign-in with a session cookie, likes with form tokens, and My played games. */
class ArcadePageTest {
    private val db = testDb()
    private val mail = CapturedMail()
    private val accounts = Accounts(db, mail, testPasswords())
    private val activity = PlayerActivity(db)
    private val creatorToken by lazy { arcadeCreatorToken(accounts, mail) }

    private fun page(
        local: Boolean = true,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = withStore { directory ->
        testApplication {
            application {
                arcade(ArcadeStore(directory), playerFixture(), owners = ArcadeOwners(accounts, OwnedGames(db), activity = activity))
                arcadePage(accounts, activity, local)
            }
            block()
        }
    }

    private fun register(email: String) {
        accounts.register(email, "correct horse", "Ada <3")
        accounts.verify(email, mail.lastCode(email))
    }

    private suspend fun HttpClient.publishGame(title: String): String {
        val created = publish(GamePackageCodec.encode(GamePackage.of(Project.blank(title))), creatorToken)
        assertEquals(HttpStatusCode.Created, created.status)
        return Json
            .parseToJsonElement(created.bodyAsText())
            .jsonObject["slug"]!!
            .jsonPrimitive.content
    }

    private suspend fun HttpClient.signIn(
        email: String,
        password: String = "correct horse",
    ): HttpResponse {
        val page = get("/sign-in")
        val formToken = csrf(page.bodyAsText())
        val cookie =
            page.headers
                .getAll(HttpHeaders.SetCookie)
                .orEmpty()
                .single { it.substringBefore('=').endsWith("spawnkit_sign_in") }
                .substringBefore(';')
        return submitForm(
            "/sign-in",
            parameters {
                append("email", email)
                append("password", password)
                append("csrf", formToken)
            },
        ) { header(HttpHeaders.Cookie, cookie) }
    }

    /** The session cookie from a sign-in answer, as a browser would send it back. */
    private fun HttpResponse.session(): String {
        val cookie = headers.getAll(HttpHeaders.SetCookie).orEmpty().single { it.startsWith("$SESSION_COOKIE=") }
        return cookie.substringBefore(';')
    }

    private suspend fun HttpClient.home(cookie: String? = null) = get("/") { cookie?.let { header(HttpHeaders.Cookie, it) } }.bodyAsText()

    private fun csrf(html: String): String = assertNotNull(Regex("name=\"csrf\" value=\"([0-9a-f]+)\"").find(html)).groupValues[1]

    @Test
    fun theListShowsEveryGameNewestFirstEscapedWithoutScripts() =
        page {
            client.publishGame("Coin Dash")
            client.publishGame("<script>alert(1)</script> & co")
            val answer = client.get("/")
            val html = answer.bodyAsText()

            assertEquals(HttpStatusCode.OK, answer.status)
            assertTrue("&lt;script&gt;alert(1)&lt;/script&gt; &amp; co" in html)
            assertFalse("<script>" in html, "titles are escaped and the page has no scripts")
            assertTrue(html.indexOf("&lt;script&gt;") < html.indexOf("Coin Dash"), "newest first")
            assertTrue("0 likes" in html && "href=\"/sign-in\"" in html)
            assertTrue("default-src 'none'" in answer.headers["Content-Security-Policy"].orEmpty())
            assertTrue("width=device-width" in html, "made for phone width")
        }

    @Test
    fun pagesUseTheLightGrayscaleDesign() =
        page {
            client.publishGame("Coin Dash")
            val html = client.get("/").bodyAsText()
            // The owner's light palette (C19), with the landing page's variable names.
            listOf("--paper:#f5f5f5", "--ink:#171717", "--muted:#505050", "--line:#cbcbcb", "--outline:#757575").forEach {
                assertTrue(it in html, "palette $it")
            }
            assertTrue("min-height:48px" in html && "border-radius:6px" in html, "48 px controls with 6 px corners")
            assertTrue("class=\"control primary\" href=\"/play/" in html, "Play is the primary action")
            listOf("#7cc4ff", "#2e7d32", "#12141a").forEach { assertFalse(it in html, "old colour $it") }
            assertTrue("<svg" in html && "<img" !in html, "an inline mark: the page loads no images")
            assertTrue("noslopify" in html, "the wordmark")
            val signIn = client.get("/sign-in").bodyAsText()
            assertTrue("<svg" in signIn && "--paper:#f5f5f5" in signIn, "the sign-in page shares the bar and palette")
            // For a look in a browser (docs/media); build/ is ignored.
            java.io
                .File("build/arcade-preview")
                .apply { mkdirs() }
                .resolve("index.html")
                .writeText(html)
            java.io.File("build/arcade-preview/sign-in.html").writeText(signIn)
        }

    @Test
    fun aSignInPostNeedsTheTokenFromItsOwnBrowser() =
        page {
            register("ada@example.com")
            val form = client.get("/sign-in")
            val formToken = csrf(form.bodyAsText())
            val otherCookie = assertNotNull(client.get("/sign-in").headers[HttpHeaders.SetCookie]).substringBefore(';')
            val data =
                parameters {
                    append("email", "ada@example.com")
                    append("password", "correct horse")
                    append("csrf", formToken)
                }

            val noCookie = client.submitForm("/sign-in", data)
            val wrongCookie = client.submitForm("/sign-in", data) { header(HttpHeaders.Cookie, otherCookie) }

            for (response in listOf(noCookie, wrongCookie)) {
                assertEquals(HttpStatusCode.Forbidden, response.status)
                assertFalse(
                    response.headers
                        .getAll(HttpHeaders.SetCookie)
                        .orEmpty()
                        .any { it.startsWith("$SESSION_COOKIE=") },
                )
            }
        }

    @Test
    fun signingInSetsASecureHttpOnlyCookieAndAWrongPasswordSaysSo() =
        page(local = false) {
            register("ada@example.com")
            val wrong = client.signIn("ada@example.com", "not the password")
            assertEquals(HttpStatusCode.Unauthorized, wrong.status)
            assertTrue("role=\"alert\"" in wrong.bodyAsText())

            val signed = client.signIn("ada@example.com")
            assertEquals(HttpStatusCode.Found, signed.status)
            val cookie =
                signed.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .single { it.startsWith("$SESSION_COOKIE=") }
            assertTrue("HttpOnly" in cookie && "Secure" in cookie && "SameSite=Lax" in cookie, cookie)
            assertTrue("Signed in as Ada &lt;3" in client.home(signed.session()), "the name is escaped")
        }

    @Test
    fun likesNeedTheSessionsFormToken() =
        page {
            register("ada@example.com")
            val slug = client.publishGame("Coin Dash")
            val cookie = client.signIn("ada@example.com").session()

            val forged =
                client.submitForm(
                    "/games/$slug/like",
                    parameters { append("csrf", "0".repeat(64)) },
                ) { header(HttpHeaders.Cookie, cookie) }
            assertEquals("/sign-in", forged.headers[HttpHeaders.Location])
            assertTrue("0 likes" in client.home(cookie), "a post from another site cannot like")

            val token = csrf(client.home(cookie))
            client.submitForm("/games/$slug/like", parameters { append("csrf", token) }) { header(HttpHeaders.Cookie, cookie) }
            val liked = client.home(cookie)
            assertTrue("1 like" in liked && "♥ Liked" in liked)
            assertTrue("1 like" in client.home(), "everyone sees the count")

            client.submitForm("/games/$slug/unlike", parameters { append("csrf", csrf(liked)) }) { header(HttpHeaders.Cookie, cookie) }
            assertTrue("0 likes" in client.home(cookie))
            val missing =
                client.submitForm(
                    "/games/nope/like",
                    parameters { append("csrf", csrf(liked)) },
                ) { header(HttpHeaders.Cookie, cookie) }
            assertEquals(HttpStatusCode.NotFound, missing.status)
            assertTrue("Signed in as Ada" in missing.bodyAsText(), "every page's bar says who is signed in")
            val again = client.get("/sign-in") { header(HttpHeaders.Cookie, cookie) }.bodyAsText()
            assertTrue("Signed in as Ada" in again && "name=\"password\"" !in again, "signed in already: the Arcade, not the form")
        }

    @Test
    fun playsAreRecordedOnlyForSignedInPlayersAndSigningOutEndsTheSession() =
        page {
            register("ada@example.com")
            val first = client.publishGame("Coin Dash")
            val second = client.publishGame("Maze Run")
            val cookie = client.signIn("ada@example.com").session()

            client.get("/play/$first/")
            assertFalse("My played games" in client.home(cookie), "an anonymous play is not recorded")
            client.get("/play/$first/") { header(HttpHeaders.Cookie, cookie) }
            client.get("/play/$second/") { header(HttpHeaders.Cookie, cookie) }
            client.get("/play/$first/player.wasm") { header(HttpHeaders.Cookie, cookie) }
            val html = client.home(cookie)
            val played = html.substringAfter("My played games").substringBefore("</section>")
            assertTrue(played.indexOf("Maze Run") in 0 until played.indexOf("Coin Dash"), "most recent first: $played")

            val out = client.submitForm("/sign-out", parameters { append("csrf", csrf(html)) }) { header(HttpHeaders.Cookie, cookie) }
            assertTrue(
                out.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .any { it.startsWith("$SESSION_COOKIE=;") && "Max-Age=0" in it },
            )
            assertTrue("href=\"/sign-in\"" in client.home(cookie), "the old cookie no longer signs in")
        }
}
