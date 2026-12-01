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
                    append("<main><section class=\"intro\"><h1>SpawnKit Arcade</h1>")
                    if (session == null) append("<p class=\"muted\">Sign in to like games and see the games you played.</p>")
                    append("</section>")
                    if (played.isNotEmpty()) {
                        append("<section><h2 class=\"heading\">My played games</h2><ul class=\"played\">")
                        played.forEach { append("<li><a href=\"/play/${esc(it.slug)}/\">${esc(it.title)}</a></li>") }
                        append("</ul></section>")
                    }
                    append("<section><h2 class=\"heading\">Games</h2>")
                    if (games.isEmpty()) {
                        append(
                            "<p class=\"empty\">No games yet. Make one in the SpawnKit builder and publish it here.</p>",
                        )
                    }
                    append("<ul class=\"games\">")
                    for (game in games) {
                        append("<li><span class=\"title\">${esc(game.title)}</span>")
                        append("<span class=\"likes\">${likes(game.likes)}</span>")
                        append("<a class=\"control primary\" href=\"/play/${esc(game.slug)}/\">Play</a>")
                        if (session != null) {
                            val action = if (game.slug in liked) "unlike" else "like"
                            append("<form method=\"post\" action=\"/games/${esc(game.slug)}/$action\">")
                            append(csrfField(session.first))
                            append(
                                "<button type=\"submit\" class=\"control like\">${if (action == "like") "♡ Like" else "♥ Liked"}</button></form>",
                            )
                        }
                        append("</li>")
                    }
                    append("</ul></section></main>")
                },
                session = session,
            )
        }
        get("/sign-in") {
            // Already signed in: the Arcade itself, which says who is signed in.
            if (call.cookieAccount(accounts) != null) return@get call.respondRedirect("/")
            val token = call.signInToken(local) ?: Tokens.newToken()
            call.response.cookies.append(signInCookie(token, local, SIGN_IN_SECONDS))
            call.respondPage("Sign in · SpawnKit Arcade", signInForm(token), session = null)
        }
        post("/sign-in") {
            val form = call.receiveParameters()
            val token = call.signInToken(local)
            if (token == null || !Tokens.same(form["csrf"].orEmpty(), csrf(token))) {
                return@post call.respondPage(
                    "Sign in · SpawnKit Arcade",
                    "<p>Open the <a href=\"/sign-in\">sign-in page</a> and try again.</p>",
                    HttpStatusCode.Forbidden,
                    call.cookieAccount(accounts),
                )
            }
            val email = form["email"].orEmpty()
            val password = form["password"].orEmpty()
            val result = withContext(Dispatchers.IO) { accounts.signIn(email, password, call.clientAddress()) }
            when (result) {
                is AuthResult.SignedIn -> {
                    call.response.cookies.append(sessionCookie(result.token, local, SESSION_SECONDS))
                    call.response.cookies.append(signInCookie("", local, 0))
                    call.respondRedirect("/")
                }

                is AuthResult.Refused -> {
                    val status = if (result.retryLater) HttpStatusCode.TooManyRequests else HttpStatusCode.Unauthorized
                    call.respondPage("Sign in · SpawnKit Arcade", signInForm(token, result.message), status, call.cookieAccount(accounts))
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
                    session,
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

/** The HttpOnly session cookie, shared by the Arcade page and the web Studio; an empty [token] with [maxAge] 0 removes it. */
internal fun sessionCookie(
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
) = buildString {
    append("<main><section class=\"intro\"><h1>Sign in</h1>")
    append("<p class=\"muted\">Like games in the SpawnKit Arcade and see the games you played.</p></section><section>")
    problem?.let { append("<p class=\"problem\" role=\"alert\">${esc(it)}</p>") }
    append("<form method=\"post\" action=\"/sign-in\" class=\"stack\">")
    append(csrfField(token))
    append("<label>Email <input type=\"email\" name=\"email\" autocomplete=\"email\" required></label>")
    append("<label>Password <input type=\"password\" name=\"password\" autocomplete=\"current-password\" required></label>")
    append("<button type=\"submit\" class=\"control primary\">Sign in</button></form>")
    append("<p class=\"muted\">No account yet? Create one in the SpawnKit builder: Project → Account.</p></section></main>")
}

/**
 * The top bar of every Arcade page (C19): the grayscale mark and wordmark linking home, then "Sign in", or who is
 * signed in with "Sign out". [signedIn] is the session token and the display name.
 */
private fun bar(signedIn: Pair<String, String>?) =
    buildString {
        append("<header class=\"bar\"><a class=\"brand\" href=\"/\">$MARK<span>noslopify</span></a>")
        if (signedIn == null) {
            append("<a class=\"control\" href=\"/sign-in\">Sign in</a>")
        } else {
            append("<form method=\"post\" action=\"/sign-out\" class=\"who\"><span>Signed in as ${esc(signedIn.second)}</span>")
            append(csrfField(signedIn.first))
            append("<button type=\"submit\" class=\"control\">Sign out</button></form>")
        }
        append("</header>")
    }

/** The noslopify mark, drawn inline in gray (no image request, so the page's CSP stays `default-src 'none'`). */
private const val MARK =
    "<svg viewBox=\"0 0 64 64\" aria-hidden=\"true\" focusable=\"false\"><rect width=\"64\" height=\"64\" fill=\"#3d3d3d\"/>" +
        "<g fill=\"#d4d4d4\"><rect x=\"24\" y=\"8\" width=\"14\" height=\"12\"/><rect x=\"16\" y=\"24\" width=\"14\" height=\"14\"/>" +
        "<rect x=\"34\" y=\"24\" width=\"14\" height=\"14\"/><rect x=\"24\" y=\"44\" width=\"14\" height=\"14\"/></g></svg>"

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
    session: Pair<String, AccountInfo>?,
) {
    val bar = bar(session?.let { it.first to it.second.displayName })
    // No scripts, no frames, forms only to this server.
    response.header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'")
    response.header(HttpHeaders.CacheControl, "no-store")
    respondText(
        "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>${esc(title)}</title>" +
            "<style>$STYLE</style></head><body><div class=\"arcade\">$bar$body</div></body></html>",
        ContentType.Text.Html.withParameter("charset", "utf-8"),
        status,
    )
}

internal const val SESSION_SECONDS: Int = 30 * 24 * 60 * 60
private const val SIGN_IN_SECONDS = 15 * 60
private val SIGN_IN_TOKEN = Regex("[A-Za-z0-9_-]{43}")

/** The owner's light grayscale palette (C19), with the landing page's variable names; controls are 48 px with 6 px corners. */
private const val STYLE =
    ":root{--paper:#f5f5f5;--panel:#ffffff;--ink:#171717;--muted:#505050;--line:#cbcbcb;--outline:#757575;" +
        "--shade:#e8e8e8;color-scheme:light}*{box-sizing:border-box}" +
        "body{margin:0;background:var(--paper);color:var(--ink);font:16px/1.5 system-ui,'Segoe UI',sans-serif}" +
        ".arcade{width:min(100% - 40px,960px);margin:0 auto}a{color:inherit}" +
        ".bar{display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:8px 14px;padding:12px 0;" +
        "border-bottom:1px solid var(--line)}.brand{display:inline-flex;align-items:center;gap:8px;min-height:48px;" +
        "font-weight:720}.brand svg{width:30px;height:30px}" +
        ".intro{padding:clamp(36px,7vw,92px) 0 clamp(26px,5vw,55px)}h1{margin:0 0 10px;font-weight:730;" +
        "font-size:clamp(34px,5vw,64px);line-height:1.04;letter-spacing:-.055em}.muted,.likes{color:var(--muted)}" +
        "section{margin-bottom:32px}.heading{font-size:1.15em;margin:0;min-height:48px;padding:8px 0;" +
        "border-bottom:1px solid var(--outline)}ul{list-style:none;padding:0;margin:0}" +
        "li{display:flex;flex-wrap:wrap;align-items:center;gap:8px;padding:10px 0;border-bottom:1px solid var(--line)}" +
        ".title{flex:1 1 100%;font-weight:650}.likes{min-width:5em;flex:1}.played li{padding:6px 0}" +
        ".empty{margin:0;padding:20px 0;border-bottom:1px solid var(--line)}form{display:inline;margin:0}" +
        ".who{display:inline-flex;flex-wrap:wrap;align-items:center;gap:8px}" +
        ".stack{display:flex;flex-direction:column;gap:12px;max-width:360px}" +
        "label{display:flex;flex-direction:column;gap:4px;font-weight:600}input{font:inherit;min-height:48px;" +
        "padding:10px;border-radius:6px;border:1px solid var(--outline);background:var(--panel);color:inherit}" +
        ".control,button{font:inherit;font-weight:640;min-height:48px;padding:0 16px;border-radius:6px;" +
        "border:1px solid var(--outline);background:var(--panel);color:var(--ink);cursor:pointer;text-decoration:none;" +
        "display:inline-flex;align-items:center;justify-content:center;gap:6px}" +
        ".control:hover,button:hover{background:var(--shade)}" +
        ".primary,.primary:hover{background:var(--ink);border-color:var(--ink);color:var(--panel)}.primary:hover{opacity:.9}" +
        ".like{font-variant-emoji:text}a:focus-visible,button:focus-visible,input:focus-visible{outline:2px solid " +
        "var(--ink);outline-offset:3px}.problem{border-left:4px solid var(--ink);background:var(--shade);" +
        "padding:8px 12px;font-weight:600}"
