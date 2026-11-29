package dev.spawnkit.accounts

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PBKDF2-HMAC-SHA256 password hashes from the JDK, stored as `$pbkdf2-sha256$i=…$salt$hash` (ADR-0010). The default
 * is OWASP's 600,000 iterations. The stored count is used to verify, so the default can be raised later without
 * breaking old hashes. Hashes in any other form (such as Argon2id from before 2026-11-29) never match; their owners
 * reset the password by email.
 */
internal class Passwords(
    private val iterations: Int = 600_000,
    private val random: SecureRandom = SecureRandom(),
) {
    init {
        require(iterations > 0) { "iterations must be positive" }
    }

    fun hash(password: String): String {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val hash = derive(password, salt, iterations)
        return "\$$SCHEME\$i=$iterations\$${b64.encodeToString(salt)}\$${b64.encodeToString(hash)}"
    }

    /** Whether [encoded] uses the password scheme this build can verify. */
    fun supports(encoded: String): Boolean = encoded.startsWith("\$$SCHEME\$")

    /** Whether [password] matches [encoded]; malformed hashes never match. */
    fun verify(
        password: String,
        encoded: String,
    ): Boolean {
        val parts = encoded.split('$')
        if (parts.size != 5 || parts[0].isNotEmpty() || parts[1] != SCHEME) return false
        val count = parts[2].removePrefix("i=").toIntOrNull()?.takeIf { parts[2].startsWith("i=") && it in 1..MAX_ITERATIONS }
        count ?: return false
        val (salt, expected) =
            try {
                b64d.decode(parts[3]) to b64d.decode(parts[4])
            } catch (_: IllegalArgumentException) {
                return false
            }
        if (salt.isEmpty() || expected.size != HASH_BYTES) return false
        return MessageDigest.isEqual(derive(password, salt, count), expected)
    }

    private fun derive(
        password: String,
        salt: ByteArray,
        count: Int,
    ): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, count, HASH_BYTES * 8)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private companion object {
        const val SCHEME = "pbkdf2-sha256"
        const val SALT_BYTES = 16
        const val HASH_BYTES = 32

        /** Refuses absurd stored counts, so a damaged row cannot make one sign-in take minutes. */
        const val MAX_ITERATIONS = 10_000_000
        val b64: Base64.Encoder = Base64.getEncoder().withoutPadding()
        val b64d: Base64.Decoder = Base64.getDecoder()
    }
}

/** Random session tokens and codes, and the SHA-256 hashes the database keeps instead of them. */
internal object Tokens {
    private val random = SecureRandom()

    /** 32 random bytes, Base64url without padding. */
    fun newToken(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))

    /** A 6-digit code. */
    fun newCode(): String = random.nextInt(1_000_000).toString().padStart(6, '0')

    /** Lowercase hex SHA-256 of [value]. */
    fun hash(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.encodeToByteArray()).joinToString("") { "%02x".format(it) }

    /** Constant-time comparison of two hashes. */
    fun same(
        a: String,
        b: String,
    ): Boolean = MessageDigest.isEqual(a.encodeToByteArray(), b.encodeToByteArray())
}

/** Counts attempts per key in a sliding window, in memory; a restart forgets them, which only relaxes the limit. */
internal class AttemptLimiter(
    private val limit: Int,
    private val windowMillis: Long,
    private val clock: () -> Long,
) {
    private val attempts = HashMap<String, ArrayDeque<Long>>()

    @Synchronized
    fun blocked(key: String): Boolean = recent(key).size >= limit

    @Synchronized
    fun record(key: String) {
        recent(key).addLast(clock())
    }

    @Synchronized
    fun clear(key: String) {
        attempts.remove(key)
    }

    private fun recent(key: String): ArrayDeque<Long> {
        val now = clock()
        val queue = attempts.getOrPut(key) { ArrayDeque() }
        while (queue.isNotEmpty() && now - queue.first() >= windowMillis) queue.removeFirst()
        return queue
    }
}
