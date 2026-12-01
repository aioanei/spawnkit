package dev.spawnkit

import io.ktor.http.ContentType
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.application
import io.ktor.server.request.contentLength
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respondText
import io.ktor.util.AttributeKey
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.charset.CharacterCodingException

/** A request refused with [status] and a plain message for the creator. */
internal class ArcadeProblem(
    val status: HttpStatusCode,
    message: String,
) : Exception(message)

/** Answers `{"error": detail}` with [status]. */
internal suspend fun ApplicationCall.respondProblem(
    status: HttpStatusCode,
    detail: String,
) {
    val error = JsonObject(mapOf("error" to JsonPrimitive(detail.take(512))))
    respondText(error.toString(), ContentType.Application.Json, status)
}

/** Addresses of the reverse proxies whose `X-Forwarded-For` the server believes (`SPAWNKIT_TRUSTED_PROXIES`). */
internal val TrustedProxies: AttributeKey<Set<String>> = AttributeKey("SpawnKitTrustedProxies")

/**
 * The network address of the client, for per-address limits. Behind a trusted reverse proxy it is the address the proxy
 * saw, read from `X-Forwarded-For` from the right, past any other trusted proxy. From anywhere else the header is
 * ignored, since any client could send it.
 */
internal fun ApplicationCall.clientAddress(): String {
    val remote = request.local.remoteAddress
    val trusted = application.attributes.getOrNull(TrustedProxies).orEmpty()
    if (remote !in trusted) return remote
    val chain =
        request.headers
            .getAll("X-Forwarded-For")
            .orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    return chain.lastOrNull { it !in trusted } ?: remote
}

/**
 * The request's session token: from `Authorization: Bearer <token>`, or, for the web Studio, from the HttpOnly session
 * cookie when the request also carries [STUDIO_HEADER]. Other sites can make a browser send the cookie but cannot add
 * a custom header without a CORS preflight, which this server never allows, so a cookie alone signs nothing in.
 * `null` when the request has neither.
 */
internal fun ApplicationCall.bearerToken(): String? {
    val header = request.headers[HttpHeaders.Authorization]
    if (header != null) {
        if (!header.startsWith("Bearer ", ignoreCase = true)) return null
        return header.substring("Bearer ".length).trim().ifEmpty { null }
    }
    if (!wantsCookieSession()) return null
    return request.cookies[SESSION_COOKIE, CookieEncoding.RAW]?.takeIf { it.isNotBlank() }
}

/** The header the web Studio sends to use the session cookie (the builder's `AccountClient.STUDIO_HEADER`). */
internal const val STUDIO_HEADER: String = "X-SpawnKit-Studio"

/** Whether the request comes from the web Studio asking for a cookie session. */
internal fun ApplicationCall.wantsCookieSession(): Boolean = request.headers[STUDIO_HEADER] == "cookie"

/** Reads a UTF-8 body of at most [maxBytes], refusing larger, slower or non-UTF-8 bodies with [tooLarge]'s problem. */
internal suspend fun ApplicationCall.readLimitedText(
    maxBytes: Int,
    tooLarge: () -> ArcadeProblem,
): String {
    if ((request.contentLength() ?: 0) > maxBytes) throw tooLarge()
    val buffer =
        withTimeoutOrNull(30_000) { receiveChannel().readBuffer(maxBytes.toLong() + 1) }
            ?: throw ArcadeProblem(HttpStatusCode.RequestTimeout, "The upload timed out. Try again.")
    if (buffer.size > maxBytes) throw tooLarge()
    return try {
        buffer.readByteArray().decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        throw ArcadeProblem(HttpStatusCode.BadRequest, "Send the request as UTF-8 text.")
    }
}
