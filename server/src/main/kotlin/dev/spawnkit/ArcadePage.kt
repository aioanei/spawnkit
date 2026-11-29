package dev.spawnkit

import dev.spawnkit.accounts.AccountInfo
import dev.spawnkit.accounts.Accounts
import dev.spawnkit.accounts.AuthResult
import dev.spawnkit.accounts.Tokens
import dev.spawnkit.data.Db
import dev.spawnkit.data.Games
import dev.spawnkit.data.Likes
import dev.spawnkit.data.Plays
import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receiveParameters
import io.ktor.server.response.header
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.upsert

/** A published game on the Arcade page, with its likes. */
internal data class ListedGame(
    val slug: String,
    val title: String,
    val likes: Long,
)

/** What players do on the Arcade page (C11c): likes, and the games a signed-in player opened. */
internal class PlayerActivity(
    private val db: Db,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Every published game, newest first, with its number of likes. */
    fun games(): List<ListedGame> =
        db.tx {
            val likes = Likes.game.count()
            val counts = Likes.select(Likes.game, likes).groupBy(Likes.game).associate { it[Likes.game] to it[likes] }
            Games
                .selectAll()
                .orderBy(Games.publishedAt to SortOrder.DESC, Games.slug to SortOrder.ASC)
                .map { ListedGame(it[Games.slug], it[Games.title], counts[it[Games.slug]] ?: 0) }
        }

    /** The games [account] liked. */
    fun liked(account: Long): Set<String> =
        db.tx {
            Likes
                .selectAll()
                .where { Likes.account eq account }
                .map { it[Likes.game] }
                .toSet()
        }

    /** Likes [slug] for [account]; `false` when there is no such game. */
    fun like(
        account: Long,
        slug: String,
    ): Boolean =
        db.tx {
            if (Games.selectAll().where { Games.slug eq slug }.empty()) return@tx false
            Likes.insertIgnore {
                it[Likes.account] = account
                it[game] = slug
            }
            true
        }

    fun unlike(
        account: Long,
        slug: String,
    ) {
        db.tx { Likes.deleteWhere { (Likes.account eq account) and (game eq slug) } }
    }

    /** Notes that [account] opened [slug] now; unknown games are ignored. */
    fun played(
        account: Long,
        slug: String,
    ) {
        db.tx {
            if (Games.selectAll().where { Games.slug eq slug }.empty()) return@tx
            Plays.upsert {
                it[Plays.account] = account
                it[game] = slug
                it[lastPlayed] = clock()
            }
        }
    }

    /** The games [account] opened, most recent first. */
    fun playedBy(account: Long): List<ListedGame> =
        db.tx {
            (Plays innerJoin Games)
                .selectAll()
                .where { Plays.account eq account }
                .orderBy(Plays.lastPlayed to SortOrder.DESC)
                .limit(MAX_PLAYED)
                .map { ListedGame(it[Games.slug], it[Games.title], 0) }
        }

    private companion object {
        const val MAX_PLAYED = 20
    }
}

/** The session cookie of the Arcade page. Its value is a session token, kept only in an HttpOnly cookie. */
internal const val SESSION_COOKIE: String = "spawnkit_session"

/** The account signed in with the Arcade page's session cookie, or `null`. */
internal suspend fun ApplicationCall.cookieAccount(accounts: Accounts): Pair<String, AccountInfo>? {
    val token = request.cookies[SESSION_COOKIE, CookieEncoding.RAW]?.takeIf { it.isNotBlank() } ?: return null
    val account = withContext(Dispatchers.IO) { accounts.account(token) } ?: return null
    return token to account
}

/**
 * The Arcade page (C11c, design §6): a server-rendered list of published games at `/`, with likes and Play. Players sign
 * in with their SpawnKit email account; the session is an HttpOnly, SameSite=Lax cookie, Secure outside [local] mode.
 * Every form carries a token derived from the session, so other sites cannot like or sign out for a player. Plain HTML
 * and CSS, no scripts.
 */
internal fun Application.arcadePage(
    accounts: Accounts,
    activity: PlayerActivity,
    local: Boolean,
) {
    routing {
        get("/") {
            val session = call.cookieAccount(accounts)
            val account = session?.second
            val games = withContext(Dispatchers.IO) { activity.games() }
            val liked = account?.let { withContext(Dispatchers.IO) { activity.liked(it.id) } }.orEmpty()
            val played = account?.let { withContext(Dispatchers.IO) { activity.playedBy(it.id) } }.orEmpty()
            call.respondPage(
                "SpawnKit Arcade",
                buildString {
                    append("<header><h1>SpawnKit Arcade</h1>")
                    if (session == null) {
                        append("<p>Sign in to like games and see the games you played.</p>")
                        append("<p><a class=\"button\" href=\"/sign-in\">Sign in</a></p>")
                    } else {
                        append("<form method=\"post\" action=\"/sign-out\"><p>Signed in as ${esc(session.second.displayName)} ")
                        append(csrfField(session.first))
                        append("<button type=\"submit\" class=\"link\">Sign out</button></p></form>")
                    }
                    append("</header><main>")
                    if (played.isNotEmpty()) {
                        append("<section><h2>My played games</h2><ul class=\"played\">")
                        played.forEach { append("<li><a href=\"/play/${esc(it.slug)}/\">${esc(it.title)}</a></li>") }
                        append("</ul></section>")
                    }
                    append("<section><h2>Games</h2>")
                    if (games.isEmpty()) append("<p>No games yet. Make one in the SpawnKit builder and publish it here.</p>")
                    append("<ul class=\"games\">")
                    for (game in games) {
                        append("<li><span class=\"title\">${esc(game.title)}</span>")
                        append("<span class=\"likes\">${likes(game.likes)}</span>")
                        append("<a class=\"button\" href=\"/play/${esc(game.slug)}/\">Play</a>")
                        if (session != null) {
                            val action = if (game.slug in liked) "unlike" else "like"
                            append("<form method=\"post\" action=\"/games/${esc(game.slug)}/$action\">")
                            append(csrfField(session.first))
                            append("<button type=\"submit\">${if (action == "like") "♡ Like" else "♥ Liked"}</button></form>")
                        }
                        append("</li>")
                    }
                    append("</ul></section></main>")
                },
            )
        }
        get("/sign-in") {
            val token = call.signInToken(local) ?: Tokens.newToken()
            call.response.cookies.append(signInCookie(token, local, SIGN_IN_SECONDS))
            call.respondPage("Sign in · SpawnKit Arcade", signInForm(token))
        }
        post("/sign-in") {
            val form = call.receiveParameters()
            val token = call.signInToken(local)
            if (token == null || !Tokens.same(form["csrf"].orEmpty(), csrf(token))) {
                return@post call.respondPage(
                    "Sign in · SpawnKit Arcade",
                    "<p>Open the <a href=\"/sign-in\">sign-in page</a> and try again.</p>",
                    HttpStatusCode.Forbidden,
                )
            }
            val email = form["email"].orEmpty()
            val password = form["password"].orEmpty()
            val result = withContext(Dispatchers.IO) { accounts.signIn(email, password, call.request.local.remoteAddress) }
            when (result) {
                is AuthResult.SignedIn -> {
                    call.response.cookies.append(sessionCookie(result.token, local, SESSION_SECONDS))
                    call.response.cookies.append(signInCookie("", local, 0))
                    call.respondRedirect("/")
                }

                is AuthResult.Refused -> {
                    val status = if (result.retryLater) HttpStatusCode.TooManyRequests else HttpStatusCode.Unauthorized
                    call.respondPage("Sign in · SpawnKit Arcade", signInForm(token, result.message), status)
                }
            }
        }
        post("/sign-out") {
            val session = call.checkedSession(accounts)
            if (session != null) withContext(Dispatchers.IO) { accounts.signOut(session.first) }
            call.response.cookies.append(sessionCookie("", local, 0))
            call.respondRedirect("/")
        }
        post("/games/{slug}/like") {
            val session = call.checkedSession(accounts) ?: return@post call.respondRedirect("/sign-in")
            val slug = call.parameters["slug"].orEmpty()
            if (!withContext(Dispatchers.IO) { activity.like(session.second.id, slug) }) {
                return@post call.respondPage(
                    "Not found · SpawnKit Arcade",
                    "<p>This game is not in the Arcade.</p>",
                    HttpStatusCode.NotFound,
                )
            }
            call.respondRedirect("/")
        }
        post("/games/{slug}/unlike") {
            val session = call.checkedSession(accounts) ?: return@post call.respondRedirect("/sign-in")
            withContext(Dispatchers.IO) { activity.unlike(session.second.id, call.parameters["slug"].orEmpty()) }
            call.respondRedirect("/")
        }
    }
}

/** The session of a form post whose token matches it; `null` when signed out or when the token is missing or wrong. */
private suspend fun RoutingCall.checkedSession(accounts: Accounts): Pair<String, AccountInfo>? {
    val session = cookieAccount(accounts) ?: return null
    val sent = receiveParameters()["csrf"].orEmpty()
    return session.takeIf { Tokens.same(sent, csrf(session.first)) }
}

/** The form token for a session: a hash of its secret token, which other sites cannot read or compute. */
private fun csrf(token: String): String = Tokens.hash("csrf:$token")

private fun csrfField(token: String) = "<input type=\"hidden\" name=\"csrf\" value=\"${csrf(token)}\">"

private fun sessionCookie(
    token: String,
    local: Boolean,
    maxAge: Int,
) = Cookie(
    SESSION_COOKIE,
    token,
    encoding = CookieEncoding.RAW,
    maxAge = maxAge,
    path = "/",
    secure = !local,
    httpOnly = true,
    extensions = mapOf("SameSite" to "Lax"),
)

private fun signInCookieName(local: Boolean) = if (local) "spawnkit_sign_in" else "__Host-spawnkit_sign_in"

private fun ApplicationCall.signInToken(local: Boolean): String? =
    request.cookies[signInCookieName(local), CookieEncoding.RAW]?.takeIf { SIGN_IN_TOKEN.matches(it) }

private fun signInCookie(
    token: String,
    local: Boolean,
    maxAge: Int,
) = Cookie(
    signInCookieName(local),
    token,
    encoding = CookieEncoding.RAW,
    maxAge = maxAge,
    path = "/",
    secure = !local,
    httpOnly = true,
    extensions = mapOf("SameSite" to "Strict"),
)

private fun signInForm(
    token: String,
    problem: String? = null,
) =
    buildString {
        append("<header><h1><a href=\"/\">SpawnKit Arcade</a></h1></header><main><section><h2>Sign in</h2>")
        problem?.let { append("<p class=\"problem\" role=\"alert\">${esc(it)}</p>") }
        append("<form method=\"post\" action=\"/sign-in\" class=\"stack\">")
        append(csrfField(token))
        append("<label>Email <input type=\"email\" name=\"email\" autocomplete=\"email\" required></label>")
        append("<label>Password <input type=\"password\" name=\"password\" autocomplete=\"current-password\" required></label>")
        append("<button type=\"submit\">Sign in</button></form>")
        append("<p>No account yet? Create one in the SpawnKit builder: Project → Account.</p></section></main>")
    }

private fun likes(count: Long) = if (count == 1L) "1 like" else "$count likes"

/** Escapes text for HTML content and double-quoted attributes. */
internal fun esc(text: String): String =
    buildString(text.length) {
        for (char in text) {
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(char)
            }
        }
    }

private suspend fun ApplicationCall.respondPage(
    title: String,
    body: String,
    status: HttpStatusCode = HttpStatusCode.OK,
) {
    // No scripts, no frames, forms only to this server.
    response.header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'")
    response.header(HttpHeaders.CacheControl, "no-store")
    respondText(
        "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>${esc(title)}</title>" +
            "<style>$STYLE</style></head><body>$body</body></html>",
        ContentType.Text.Html.withParameter("charset", "utf-8"),
        status,
    )
}

private const val SESSION_SECONDS = 30 * 24 * 60 * 60
private const val SIGN_IN_SECONDS = 15 * 60
private val SIGN_IN_TOKEN = Regex("[A-Za-z0-9_-]{43}")

private const val STYLE =
    "body{margin:0 auto;max-width:760px;padding:16px;font:16px/1.5 system-ui,sans-serif;background:#12141a;color:#e8eaf0}" +
        "a{color:#7cc4ff}h1 a{color:inherit;text-decoration:none}h1{margin:.2em 0}h2{font-size:1.15em;margin-top:1.5em}" +
        "ul{list-style:none;padding:0}li{display:flex;flex-wrap:wrap;align-items:center;gap:8px;padding:10px 0;" +
        "border-bottom:1px solid #2a2e38}.title{flex:1 1 100%;font-weight:600}.likes{color:#9aa3b5;min-width:5em;flex:1}" +
        "form{display:inline;margin:0}.stack{display:flex;flex-direction:column;gap:12px;max-width:360px}" +
        "label{display:flex;flex-direction:column;gap:4px}input{font:inherit;padding:10px;border-radius:8px;" +
        "border:1px solid #3a3f4c;background:#1b1e26;color:inherit}" +
        "button,.button{font:inherit;min-height:44px;padding:8px 16px;border-radius:22px;border:1px solid #3a3f4c;" +
        "background:#1f2430;color:#e8eaf0;cursor:pointer;text-decoration:none;display:inline-flex;align-items:center}" +
        ".button{background:#2e7d32;border-color:#2e7d32}.link{border:none;background:none;color:#7cc4ff;padding:0;" +
        "min-height:0;text-decoration:underline}.problem{color:#ffb4a9}.played li{padding:6px 0}"
