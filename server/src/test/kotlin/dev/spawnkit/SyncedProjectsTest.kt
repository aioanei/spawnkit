package dev.spawnkit

import dev.spawnkit.accounts.Accounts
import dev.spawnkit.accounts.AuthResult
import dev.spawnkit.accounts.CapturedMail
import dev.spawnkit.accounts.testDb
import dev.spawnkit.accounts.testPasswords
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.ProjectCodec
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Save to my account and Open from my account (C11c): revisions, conflicts, quotas and privacy between accounts. */
class SyncedProjectsTest {
    private val db = testDb()
    private val mail = CapturedMail()
    private val accounts = Accounts(db, mail, testPasswords())
    private val first = ProjectCodec.encode(Project.blank("Rocket Run"))
    private val second = ProjectCodec.encode(Project.blank("Rocket Run 2"))

    private fun token(email: String): String {
        accounts.register(email, "correct horse", email.substringBefore('@'))
        return assertIs<AuthResult.SignedIn>(accounts.verify(email, mail.lastCode(email))).token
    }

    private fun sync(
        maxProjects: Int = SyncedProjects.MAX_PROJECTS,
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application { syncRoutes(accounts, SyncedProjects(db, maxProjects)) }
        block()
    }

    private suspend fun HttpResponse.json(): JsonObject = Json.parseToJsonElement(bodyAsText()).jsonObject

    private suspend fun HttpClient.create(
        document: String,
        token: String,
    ) = post("/api/me/projects") {
        bearerAuth(token)
        setBody(document)
    }

    private suspend fun HttpClient.save(
        id: Long,
        base: Long,
        document: String,
        token: String,
    ) = put("/api/me/projects/$id?base=$base") {
        bearerAuth(token)
        setBody(document)
    }

    @Test
    fun aSavedProjectIsListedAndOpensAsTheSameDocument() =
        sync {
            val ada = token("ada@example.com")
            val created = client.create(first, ada)
            assertEquals(HttpStatusCode.Created, created.status)
            val entry = created.json()
            assertEquals("Rocket Run", entry["name"]!!.jsonPrimitive.content)
            assertEquals(1, entry["revision"]!!.jsonPrimitive.long)
            val id = entry["id"]!!.jsonPrimitive.long

            val list = Json.parseToJsonElement(client.get("/api/me/projects") { bearerAuth(ada) }.bodyAsText()).jsonArray
            assertEquals(1, list.size)
            assertEquals(first.length.toLong(), list[0].jsonObject["chars"]!!.jsonPrimitive.long)
            assertTrue("document" !in list[0].jsonObject, "the list never carries documents")

            val opened = client.get("/api/me/projects/$id") { bearerAuth(ada) }
            assertEquals("no-store", opened.headers["Cache-Control"])
            assertEquals(first, opened.json()["document"]!!.jsonPrimitive.content)
        }

    @Test
    fun eachSaveIsARevisionAndAnOlderBaseIsRefusedWithoutOverwriting() =
        sync {
            val ada = token("ada@example.com")
            val id =
                client
                    .create(first, ada)
                    .json()["id"]!!
                    .jsonPrimitive.long

            val saved = client.save(id, 1, second, ada)
            assertEquals(HttpStatusCode.OK, saved.status)
            assertEquals(2, saved.json()["revision"]!!.jsonPrimitive.long)
            assertEquals("Rocket Run 2", saved.json()["name"]!!.jsonPrimitive.content)

            // Another device still on revision 1 tries to save.
            val stale = client.save(id, 1, first, ada)
            assertEquals(HttpStatusCode.Conflict, stale.status)
            assertEquals(CONFLICT, stale.json()["error"]!!.jsonPrimitive.content)
            assertEquals(
                2,
                stale
                    .json()["project"]!!
                    .jsonObject["revision"]!!
                    .jsonPrimitive.long,
            )
            val kept = client.get("/api/me/projects/$id") { bearerAuth(ada) }.json()
            assertEquals(second, kept["document"]!!.jsonPrimitive.content, "the newer revision is kept")
        }

    @Test
    fun anotherAccountCannotSeeOpenSaveOrDeleteAProject() =
        sync {
            val ada = token("ada@example.com")
            val bob = token("bob@example.com")
            val id =
                client
                    .create(first, ada)
                    .json()["id"]!!
                    .jsonPrimitive.long

            assertEquals("[]", client.get("/api/me/projects") { bearerAuth(bob) }.bodyAsText())
            assertEquals(HttpStatusCode.NotFound, client.get("/api/me/projects/$id") { bearerAuth(bob) }.status)
            assertEquals(HttpStatusCode.NotFound, client.save(id, 1, second, bob).status)
            assertEquals(HttpStatusCode.NotFound, client.delete("/api/me/projects/$id") { bearerAuth(bob) }.status)
            assertEquals(HttpStatusCode.Unauthorized, client.get("/api/me/projects").status)
            assertEquals(
                first,
                client
                    .get("/api/me/projects/$id") { bearerAuth(ada) }
                    .json()["document"]!!
                    .jsonPrimitive.content,
            )
        }

    @Test
    fun onlyRealProjectsAreKeptAndTheQuotaIsEnforced() =
        sync(maxProjects = 2) {
            val ada = token("ada@example.com")
            val invalid = client.create("{\"format\":\"something else\"}", ada)
            assertEquals(HttpStatusCode.BadRequest, invalid.status)
            assertTrue(
                invalid
                    .json()["error"]!!
                    .jsonPrimitive.content
                    .startsWith("This is not a SpawnKit project"),
            )

            assertEquals(HttpStatusCode.Created, client.create(first, ada).status)
            assertEquals(HttpStatusCode.Created, client.create(second, ada).status)
            val full = client.create(first, ada)
            assertEquals(HttpStatusCode.Conflict, full.status)
            assertTrue("2 games" in full.json()["error"]!!.jsonPrimitive.content)
            assertEquals(
                HttpStatusCode.BadRequest,
                client.put("/api/me/projects/1") { bearerAuth(ada) }.status,
                "a save names its base revision",
            )
        }

    @Test
    fun deletingAProjectOrTheAccountRemovesIt() =
        sync {
            val ada = token("ada@example.com")
            val id =
                client
                    .create(first, ada)
                    .json()["id"]!!
                    .jsonPrimitive.long
            client.create(second, ada)
            assertEquals(HttpStatusCode.NoContent, client.delete("/api/me/projects/$id") { bearerAuth(ada) }.status)
            assertEquals(HttpStatusCode.NotFound, client.get("/api/me/projects/$id") { bearerAuth(ada) }.status)

            val account = accounts.account(ada)!!.id
            accounts.delete(ada)
            assertEquals(emptyList(), SyncedProjects(db).list(account))
        }
}
