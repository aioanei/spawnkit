package dev.spawnkit.accounts

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.math.BigInteger
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.time.Duration
import java.util.Base64

/** What a verified Google ID token says about its person. */
internal data class GoogleIdentity(
    /** Google's stable account ID (`sub`). */
    val subject: String,
    val email: String,
    val name: String?,
)

/** Google's public signing keys, by key ID. */
internal fun interface GoogleKeys {
    fun key(id: String): PublicKey?
}

/**
 * Verifies Google ID tokens for "Sign in with Google" (C11c, design §6), with the JDK only: the RS256 signature against
 * Google's keys, the issuer, the audience (one of this server's OAuth client IDs), the expiry and a verified email.
 */
internal class GoogleSignIn(
    /** OAuth client IDs whose tokens this server accepts (`SPAWNKIT_GOOGLE_CLIENT_IDS`). The first is given to clients. */
    val clientIds: List<String>,
    private val keys: GoogleKeys = GoogleCerts(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    init {
        require(clientIds.isNotEmpty()) { "Google sign-in needs at least one OAuth client ID" }
    }

    /** The client ID builders and the Arcade page ask Google for tokens with. */
    val clientId: String get() = clientIds.first()

    /** The identity in [idToken], or `null` when the token is not a valid, current Google token for this server. */
    fun verify(idToken: String): GoogleIdentity? {
        val parts = idToken.trim().split('.')
        if (parts.size != 3) return null
        val header = decodeObject(parts[0]) ?: return null
        val claims = decodeObject(parts[1]) ?: return null
        if (header.text("alg") != "RS256") return null
        val key = header.text("kid")?.let(keys::key) ?: return null
        val signature = runCatching { Base64.getUrlDecoder().decode(parts[2]) }.getOrNull() ?: return null
        val signed =
            runCatching {
                Signature.getInstance("SHA256withRSA").run {
                    initVerify(key)
                    update("${parts[0]}.${parts[1]}".encodeToByteArray())
                    verify(signature)
                }
            }.getOrDefault(false)
        if (!signed) return null
        if (claims.text("iss") !in ISSUERS) return null
        val audiences =
            when (val aud = claims["aud"]) {
                is JsonPrimitive -> listOfNotNull(aud.contentOrNull)
                is JsonArray -> aud.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                else -> emptyList()
            }
        if (audiences.none { it in clientIds }) return null
        val now = clock() / 1000
        val expires = (claims["exp"] as? JsonPrimitive)?.longOrNull ?: return null
        if (expires + SKEW_SECONDS < now) return null
        val issued = (claims["iat"] as? JsonPrimitive)?.longOrNull
        if (issued != null && issued - SKEW_SECONDS > now) return null
        val verifiedEmail = (claims["email_verified"] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.contentOrNull == "true") }
        if (verifiedEmail != true) return null
        val subject = claims.text("sub")?.takeIf { it.isNotBlank() } ?: return null
        val email =
            claims
                .text("email")
                ?.trim()
                ?.lowercase()
                ?.takeIf { '@' in it } ?: return null
        return GoogleIdentity(subject, email, claims.text("name")?.trim()?.takeIf { it.isNotEmpty() })
    }

    private fun decodeObject(part: String): JsonObject? =
        runCatching { Json.parseToJsonElement(Base64.getUrlDecoder().decode(part).decodeToString()).jsonObject }.getOrNull()

    private fun JsonObject.text(name: String): String? = (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private companion object {
        val ISSUERS = setOf("accounts.google.com", "https://accounts.google.com")
        const val SKEW_SECONDS = 60L
    }
}

/**
 * Google's signing keys from its JWKS endpoint, cached for as long as Google says (`Cache-Control: max-age`). An unknown
 * key ID refreshes the set, at most once a minute, since Google rotates keys.
 */
internal class GoogleCerts(
    private val url: String = "https://www.googleapis.com/oauth2/v3/certs",
    private val clock: () -> Long = System::currentTimeMillis,
    private val fetch: (String) -> Pair<String, Long?> = ::download,
) : GoogleKeys {
    private var keys: Map<String, PublicKey> = emptyMap()
    private var expiresAt = 0L
    private var fetchedAt = Long.MIN_VALUE / 2

    @Synchronized
    override fun key(id: String): PublicKey? {
        val now = clock()
        val stale = now >= expiresAt
        if ((stale || id !in keys) && now - fetchedAt >= MIN_REFRESH_MILLIS) {
            fetchedAt = now
            runCatching { fetch(url) }.getOrNull()?.let { (body, maxAge) ->
                keys = parse(body)
                expiresAt = now + (maxAge ?: DEFAULT_SECONDS) * 1000
            }
        }
        return keys[id]
    }

    companion object {
        private const val MIN_REFRESH_MILLIS = 60_000L
        private const val DEFAULT_SECONDS = 3_600L

        /** RSA keys in a JWKS document, by key ID. */
        fun parse(body: String): Map<String, PublicKey> {
            val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyMap()
            val factory = KeyFactory.getInstance("RSA")
            return (root["keys"] as? JsonArray)
                .orEmpty()
                .mapNotNull { element ->
                    val key = element as? JsonObject ?: return@mapNotNull null

                    fun field(name: String) = (key[name] as? JsonPrimitive)?.contentOrNull
                    if (field("kty") != "RSA") return@mapNotNull null
                    val id = field("kid") ?: return@mapNotNull null
                    val modulus = field("n") ?: return@mapNotNull null
                    val exponent = field("e") ?: return@mapNotNull null
                    runCatching {
                        val decoder = Base64.getUrlDecoder()
                        id to
                            factory.generatePublic(
                                RSAPublicKeySpec(BigInteger(1, decoder.decode(modulus)), BigInteger(1, decoder.decode(exponent))),
                            )
                    }.getOrNull()
                }.toMap()
        }

        private val http: HttpClient by lazy { HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build() }

        private fun download(url: String): Pair<String, Long?> {
            val response =
                http.send(
                    HttpRequest
                        .newBuilder(URI(url))
                        .timeout(Duration.ofSeconds(10))
                        .GET()
                        .build(),
                    HttpResponse.BodyHandlers.ofString(),
                )
            check(response.statusCode() == 200) { "Google keys answered ${response.statusCode()}" }
            val maxAge =
                response
                    .headers()
                    .firstValue("Cache-Control")
                    .orElse("")
                    .split(',')
                    .map { it.trim() }
                    .firstOrNull { it.startsWith("max-age=") }
                    ?.removePrefix("max-age=")
                    ?.toLongOrNull()
            return response.body() to maxAge
        }
    }
}
