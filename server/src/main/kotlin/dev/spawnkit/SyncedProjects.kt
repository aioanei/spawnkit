package dev.spawnkit

import dev.spawnkit.accounts.Accounts
import dev.spawnkit.accounts.signedIn
import dev.spawnkit.data.Db
import dev.spawnkit.data.Projects
import dev.spawnkit.editing.ProjectCodec
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.charLength
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update

/** A project kept in an account (C11c), without its document. */
internal data class SyncedProject(
    val id: Long,
    val name: String,
    val revision: Long,
    val updatedAt: Long,
    val chars: Int,
) {
    fun json(): JsonObject =
        JsonObject(
            mapOf(
                "id" to JsonPrimitive(id),
                "name" to JsonPrimitive(name),
                "revision" to JsonPrimitive(revision),
                "updatedAt" to JsonPrimitive(updatedAt),
                "chars" to JsonPrimitive(chars),
            ),
        )
}

/** What saving over a stored project did. */
internal sealed class SaveResult {
    data class Saved(
        val project: SyncedProject,
    ) : SaveResult()

    /** The stored copy is newer than the one the creator started from: nothing was written. */
    data class Conflict(
        val current: SyncedProject,
    ) : SaveResult()

    data object Missing : SaveResult()
}

/**
 * Projects synced to accounts (C11c, design §6): each save is a revision, and saving over a newer revision is refused,
 * so two devices never silently overwrite each other. Every stored document is a project [ProjectCodec] can open.
 */
internal class SyncedProjects(
    private val db: Db,
    private val maxProjects: Int = MAX_PROJECTS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** The projects of [account], most recently saved first. */
    fun list(account: Long): List<SyncedProject> =
        db.tx {
            Projects
                .select(Projects.id, Projects.name, Projects.revision, Projects.updatedAt, chars)
                .where { Projects.owner eq account }
                .orderBy(Projects.updatedAt to SortOrder.DESC, Projects.id to SortOrder.DESC)
                .map(::entry)
        }

    /** [id] with its document, or `null` when [account] has no such project. */
    fun open(
        account: Long,
        id: Long,
    ): Pair<SyncedProject, String>? =
        db.tx {
            Projects
                .selectAll()
                .where { (Projects.id eq id) and (Projects.owner eq account) }
                .singleOrNull()
                ?.let { row ->
                    row[Projects.document].let {
                        SyncedProject(row[Projects.id], row[Projects.name], row[Projects.revision], row[Projects.updatedAt], it.length) to
                            it
                    }
                }
        }

    /** Stores [document] as a new project of [account], revision 1. */
    fun create(
        account: Long,
        document: String,
    ): SyncedProject {
        val name = checkedName(document)
        return db.tx {
            val count = Projects.selectAll().where { Projects.owner eq account }.count()
            if (count >= maxProjects) {
                throw ArcadeProblem(
                    HttpStatusCode.Conflict,
                    "Your account already keeps $maxProjects games, the most it can. Delete one in Open from my account first.",
                )
            }
            val now = clock()
            val id =
                Projects.insert {
                    it[owner] = account
                    it[Projects.name] = name
                    it[revision] = 1
                    it[Projects.document] = document
                    it[updatedAt] = now
                } get Projects.id
            SyncedProject(id, name, 1, now, document.length)
        }
    }

    /** Saves [document] over [id] when its stored revision is still [baseRevision]. */
    fun save(
        account: Long,
        id: Long,
        baseRevision: Long,
        document: String,
    ): SaveResult {
        val name = checkedName(document)
        return db.tx {
            val row =
                Projects
                    .select(Projects.id, Projects.name, Projects.revision, Projects.updatedAt, chars)
                    .where { (Projects.id eq id) and (Projects.owner eq account) }
                    .singleOrNull() ?: return@tx SaveResult.Missing
            val current = entry(row)
            if (current.revision != baseRevision) return@tx SaveResult.Conflict(current)
            val now = clock()
            Projects.update({ (Projects.id eq id) and (Projects.owner eq account) }) {
                it[Projects.name] = name
                it[revision] = baseRevision + 1
                it[Projects.document] = document
                it[updatedAt] = now
            }
            SaveResult.Saved(SyncedProject(id, name, baseRevision + 1, now, document.length))
        }
    }

    /** Deletes [id]; `false` when [account] has no such project. */
    fun delete(
        account: Long,
        id: Long,
    ): Boolean = db.tx { Projects.deleteWhere { (Projects.id eq id) and (Projects.owner eq account) } > 0 }

    /** The document's length in characters, computed by the database so listing never loads documents. */
    private val chars = Projects.document.charLength()

    private fun entry(row: ResultRow) =
        SyncedProject(row[Projects.id], row[Projects.name], row[Projects.revision], row[Projects.updatedAt], row[chars] ?: 0)

    /** The project's name, after checking the whole document opens as a SpawnKit project. */
    private fun checkedName(document: String): String {
        val project =
            try {
                ProjectCodec.decode(document)
            } catch (problem: IllegalArgumentException) {
                throw ArcadeProblem(HttpStatusCode.BadRequest, "This is not a SpawnKit project: ${problem.message.orEmpty()}".trim())
            }
        return project.name
            .trim()
            .ifEmpty { "Untitled game" }
            .take(MAX_NAME)
    }

    companion object {
        /** The most projects one account keeps. */
        const val MAX_PROJECTS: Int = 50
        private const val MAX_NAME = 100
    }
}

/**
 * `/api/me/projects`: Save to my account and Open from my account (C11c). The request body is the project file itself;
 * saving over a project names the revision it started from in `?base=`, and a newer stored revision answers 409.
 * Another account's project answers 404, as if it did not exist.
 */
internal fun Application.syncRoutes(
    accounts: Accounts,
    projects: SyncedProjects,
) {
    routing {
        get("/api/me/projects") {
            call.syncResponse {
                val account = signedIn(accounts).second
                val list = withContext(Dispatchers.IO) { projects.list(account.id) }
                respondText(JsonArray(list.map(SyncedProject::json)).toString(), ContentType.Application.Json)
            }
        }
        post("/api/me/projects") {
            call.syncResponse {
                val account = signedIn(accounts).second
                val document = readDocument()
                val created = withContext(Dispatchers.IO) { projects.create(account.id, document) }
                respondText(created.json().toString(), ContentType.Application.Json, HttpStatusCode.Created)
            }
        }
        get("/api/me/projects/{id}") {
            call.syncResponse {
                val account = signedIn(accounts).second
                val (entry, document) = withContext(Dispatchers.IO) { projects.open(account.id, projectId()) } ?: throw missing()
                response.header(HttpHeaders.CacheControl, "no-store")
                val body = JsonObject(entry.json() + ("document" to JsonPrimitive(document)))
                respondText(body.toString(), ContentType.Application.Json)
            }
        }
        put("/api/me/projects/{id}") {
            call.syncResponse {
                val account = signedIn(accounts).second
                val id = projectId()
                val base =
                    request.queryParameters["base"]?.toLongOrNull()
                        ?: throw ArcadeProblem(HttpStatusCode.BadRequest, "Say which revision this save started from (?base=).")
                val document = readDocument()
                when (val result = withContext(Dispatchers.IO) { projects.save(account.id, id, base, document) }) {
                    is SaveResult.Saved -> {
                        respondText(result.project.json().toString(), ContentType.Application.Json)
                    }

                    is SaveResult.Conflict -> {
                        val body =
                            JsonObject(
                                mapOf(
                                    "error" to JsonPrimitive(CONFLICT),
                                    "project" to result.current.json(),
                                ),
                            )
                        respondText(body.toString(), ContentType.Application.Json, HttpStatusCode.Conflict)
                    }

                    SaveResult.Missing -> {
                        throw missing()
                    }
                }
            }
        }
        delete("/api/me/projects/{id}") {
            call.syncResponse {
                val account = signedIn(accounts).second
                if (!withContext(Dispatchers.IO) { projects.delete(account.id, projectId()) }) throw missing()
                respond(HttpStatusCode.NoContent)
            }
        }
    }
}

/** The message for a save over a newer revision; the builder keeps both copies. */
internal const val CONFLICT: String = "This game was saved from another device since you opened it. Nothing was overwritten."

private fun RoutingCall.projectId(): Long = parameters["id"]?.toLongOrNull() ?: throw missing()

private fun missing() = ArcadeProblem(HttpStatusCode.NotFound, "This game is not in your account. It may have been deleted.")

private suspend fun RoutingCall.readDocument(): String =
    readLimitedText(MAX_PROJECT_BYTES) {
        ArcadeProblem(HttpStatusCode.PayloadTooLarge, "This game is too large to keep in your account.")
    }.also {
        if (it.length >
            ProjectCodec.MAX_FILE_CHARS
        ) {
            throw ArcadeProblem(HttpStatusCode.PayloadTooLarge, "This game is too large to keep in your account.")
        }
    }

/**
 * Largest project body in UTF-8 bytes: a project file is limited in UTF-16 characters, and one character takes up to
 * three UTF-8 bytes. The character limit is checked after reading.
 */
private const val MAX_PROJECT_BYTES: Int = 3 * ProjectCodec.MAX_FILE_CHARS

private suspend fun RoutingCall.syncResponse(block: suspend RoutingCall.() -> Unit) {
    try {
        block()
    } catch (problem: ArcadeProblem) {
        respondProblem(problem.status, problem.message ?: "The request failed.")
    }
}
