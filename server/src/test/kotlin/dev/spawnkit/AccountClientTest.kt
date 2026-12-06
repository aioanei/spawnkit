package dev.spawnkit

import dev.spawnkit.accounts.Accounts
import dev.spawnkit.accounts.AuthResult
import dev.spawnkit.accounts.CapturedMail
import dev.spawnkit.accounts.authRoutes
import dev.spawnkit.accounts.testDb
import dev.spawnkit.accounts.testPasswords
import dev.spawnkit.ai.AccountClient
import dev.spawnkit.ai.AccountException
import dev.spawnkit.ai.CloudProject
import dev.spawnkit.ai.ProjectConflict
import dev.spawnkit.editing.GamePackage
import dev.spawnkit.editing.GamePackageCodec
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.ProjectCodec
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.application.Application
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The builder's account client (C11b) against the real C11a routes on the Ktor test host. */
class AccountClientTest {
    private val db = testDb()
    private val mail = CapturedMail()
    private val accounts = Accounts(db, mail, testPasswords())
    private val first = GamePackageCodec.encode(GamePackage.of(Project.blank("First")))
    private val second = GamePackageCodec.encode(GamePackage.of(Project.blank("Second")))

    private fun server(
        module: Application.() -> Unit = {
            authRoutes(accounts)
            arcade(
                ArcadeStore(
                    java.nio.file.Files
                        .createTempDirectory("client-arcade"),
                ),
                playerFixture(),
                owners = ArcadeOwners(accounts, OwnedGames(db)),
            )
            syncRoutes(accounts, SyncedProjects(db))
        },
        block: suspend ApplicationTestBuilder.(AccountClient) -> Unit,
    ) = testApplication {
        application(module)
        block(AccountClient("", client))
    }

    @Test
    fun keepSaveConflictOpenAndDeleteGamesInTheAccount() =
        server { api ->
            api.register("ada@example.com", "correct horse", "Ada")
            val token = api.verify("ada@example.com", mail.lastCode("ada@example.com")).token
            val rocket = ProjectCodec.encode(Project.blank("Rocket Run"))
            val moon = ProjectCodec.encode(Project.blank("Moon Run"))

            val kept = api.createProject(token, rocket)
            assertEquals(CloudProject(kept.id, "Rocket Run", 1, kept.updatedAt, rocket.length), kept)
            val saved = api.saveProject(token, kept.id, 1, moon)
            assertEquals(2, saved.revision)
            assertEquals("Moon Run", saved.name)

            val conflict = assertFailsWith<ProjectConflict> { api.saveProject(token, kept.id, 1, rocket) }
            assertEquals(409, conflict.status)
            assertEquals(saved, conflict.current, "the newer copy, so the builder can keep both")
            assertContains(conflict.message.orEmpty(), "Nothing was overwritten")

            assertEquals(listOf(saved), api.projects(token))
            assertEquals(saved to moon, api.openProject(token, kept.id))
            assertEquals(400, assertFailsWith<AccountException> { api.createProject(token, "{}") }.status)
            api.deleteProject(token, kept.id)
            assertEquals(404, assertFailsWith<AccountException> { api.openProject(token, kept.id) }.status)
            assertFalse(assertFailsWith<AccountException> { api.openProject(token, kept.id) } is ProjectConflict)
        }

    @Test
    fun registerVerifySignInAndReadMe() =
        server { api ->
            assertContains(api.register("ada@example.com", "correct horse", "Ada"), "code")
            val verified = api.verify("ada@example.com", mail.lastCode("ada@example.com"))
            assertEquals("Ada", verified.account.displayName)
            assertFalse(verified.token in verified.toString(), "the token never appears in logs")

            val session = api.signIn("ada@example.com", "correct horse")

            assertEquals(verified.account, api.me(session.token))
            api.signOut(session.token)
            assertEquals(401, assertFailsWith<AccountException> { api.me(session.token) }.status)
        }

    @Test
    fun resetAndDelete() =
        server { api ->
            api.register("ada@example.com", "correct horse", "Ada")
            api.verify("ada@example.com", mail.lastCode("ada@example.com"))
            assertContains(api.requestReset("ada@example.com"), "code")

            val reset = api.reset("ada@example.com", mail.lastCode("ada@example.com"), "brand new pass")
            api.deleteAccount(reset.token)

            assertEquals(401, assertFailsWith<AccountException> { api.signIn("ada@example.com", "brand new pass") }.status)
        }

    @Test
    fun publishListRepublishAndUnpublishAsTheOwner() =
        server { api ->
            api.register("ada@example.com", "correct horse", "Ada")
            val token = api.verify("ada@example.com", mail.lastCode("ada@example.com")).token

            val game = api.publish(token, first)
            assertEquals("First", game.title)
            assertTrue(game.playUrl.endsWith("/play/${game.slug}/"))
            assertEquals(listOf(game), api.myGames(token))

            val updated = api.republish(token, game.slug, second)
            assertEquals(game.copy(title = "Second"), updated)

            api.unpublish(token, game.slug)
            assertEquals(emptyList(), api.myGames(token))
            val signedOut = assertFailsWith<AccountException> { api.publish(null, first) }
            assertEquals(401, signedOut.status)
        }

    @Test
    fun refusalsCarryTheServerMessage() =
        server { api ->
            val wrong = assertFailsWith<AccountException> { api.signIn("ada@example.com", "wrong password") }
            assertEquals(401, wrong.status)
            assertContains(wrong.message.orEmpty(), "not right")
            val invalid = assertFailsWith<AccountException> { api.register("nope", "correct horse", "Ada") }
            assertEquals(400, invalid.status)
            assertContains(invalid.message.orEmpty(), "valid email")
        }

    @Test
    fun statusTellsWhetherEmailAndAiAreAvailable() =
        server(
            module = { spawnkit(ServerConfig.fromEnvironment(mapOf("SPAWNKIT_DATA_DIR" to testDataDir(), "SPAWNKIT_LOCAL" to "1"))) },
        ) { api ->
            val status = api.status()
            assertTrue(status.emailSignIn)
            assertFalse(status.aiAvailable)
            assertContains(status.ai, "not set up")
        }

    @Test
    fun anUnreachableServerExplainsItself() =
        server { _ ->
            val offline = AccountClient("http://127.0.0.1:1", io.ktor.client.HttpClient())
            val problem = assertFailsWith<AccountException> { offline.status() }
            assertContains(problem.message.orEmpty(), "reach")
        }

    @Test
    fun aWebStudioSessionLivesInAnHttpOnlyCookie() =
        testApplication {
            application {
                authRoutes(accounts, local = true)
                syncRoutes(accounts, SyncedProjects(db))
            }
            val browser = createClient { install(HttpCookies) }
            val api = AccountClient("", browser, cookieSession = true)
            api.register("ada@example.com", "correct horse", "Ada")
            val session = api.verify("ada@example.com", mail.lastCode("ada@example.com"))

            assertEquals(AccountClient.COOKIE_SESSION, session.token, "the real token never reaches page scripts")
            val signIn =
                client.post("/api/auth/sign-in") {
                    header(AccountClient.STUDIO_HEADER, "cookie")
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"ada@example.com","password":"correct horse"}""")
                }
            val cookie = signIn.headers[HttpHeaders.SetCookie].orEmpty()
            assertContains(cookie, "HttpOnly")
            assertContains(cookie, "SameSite=Lax")
            assertContains(signIn.bodyAsText(), "\"token\":\"cookie\"")

            assertEquals("Ada", api.me(session.token).displayName)
            assertEquals(emptyList(), api.projects(session.token))

            api.signOut(session.token)
            assertEquals(401, assertFailsWith<AccountException> { api.me(session.token) }.status)
        }

    @Test
    fun browserPublishingRequiresTheStudioHeaderAndSessionCookie() =
        withStore { directory ->
            testApplication {
                application {
                    authRoutes(accounts, local = true)
                    arcade(ArcadeStore(directory), playerFixture(), owners = ArcadeOwners(accounts, OwnedGames(db)))
                }
                val browser = createClient { install(HttpCookies) }
                val api = AccountClient("", browser, cookieSession = true)
                api.register("ada@example.com", "correct horse", "Ada")
                val session = api.verify("ada@example.com", mail.lastCode("ada@example.com"))

                assertEquals(HttpStatusCode.Unauthorized, browser.get("/api/me").status)
                assertEquals(HttpStatusCode.Unauthorized, browser.publish(first).status)
                assertEquals(emptyList(), api.myGames(session.token))

                val game = api.publish(session.token, first)
                assertEquals(listOf(game), api.myGames(session.token))
            }
        }

    @Test
    fun signingInOverAnOldCookieRevokesItAndSigningOutAlwaysClearsIt() =
        testApplication {
            application { authRoutes(accounts, local = true) }
            val api = AccountClient("", createClient { install(HttpCookies) }, cookieSession = true)
            api.register("ada@example.com", "correct horse", "Ada")
            api.verify("ada@example.com", mail.lastCode("ada@example.com"))
            val old = accounts.signIn("ada@example.com", "correct horse", "test") as AuthResult.SignedIn

            val again =
                client.post("/api/auth/sign-in") {
                    header(AccountClient.STUDIO_HEADER, "cookie")
                    header(HttpHeaders.Cookie, "spawnkit_session=${old.token}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"ada@example.com","password":"correct horse"}""")
                }
            assertEquals(HttpStatusCode.OK, again.status)
            assertNull(accounts.account(old.token), "the session the cookie held is revoked")

            accounts.signOut(old.token)
            val out =
                client.post("/api/auth/sign-out") {
                    header(AccountClient.STUDIO_HEADER, "cookie")
                    header(HttpHeaders.Cookie, "spawnkit_session=${old.token}")
                }
            assertEquals(HttpStatusCode.Unauthorized, out.status)
            assertContains(out.headers[HttpHeaders.SetCookie].orEmpty(), "spawnkit_session=;")
        }

    private fun testDataDir(): String =
        java.nio.file.Files
            .createTempDirectory(
                java.nio.file.Files
                    .createDirectories(
                        java.nio.file.Path
                            .of("build"),
                    ),
                "client-",
            ).toString()
}
