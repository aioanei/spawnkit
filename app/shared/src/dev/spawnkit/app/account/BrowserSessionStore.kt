package dev.spawnkit.app.account

import dev.spawnkit.ai.AccountClient
import dev.spawnkit.app.CreatorMode
import dev.spawnkit.app.assistant.MemorySecretStore
import dev.spawnkit.app.assistant.SecretStore

/** The page's key-value storage (`localStorage`); reads return `null` and writes do nothing where it is blocked. */
interface BrowserStorage {
    fun get(key: String): String?

    fun set(
        key: String,
        value: String,
    )

    fun remove(key: String)
}

/**
 * The web Studio's secret store. The session itself is an HttpOnly cookie that page scripts cannot read, so the page
 * keeps only what a reload needs to show the creator signed in: the server address, the placeholder token
 * [AccountClient.COOKIE_SESSION] and who is signed in, plus the creator's [CreatorMode]. A real token or an AI model key is never written to [storage];
 * those stay in memory until the tab closes, as before.
 */
class BrowserSessionStore(
    private val storage: BrowserStorage,
) : SecretStore {
    private val memory = MemorySecretStore()

    /** Model keys are still kept only while the tab is open. */
    override val persistent: Boolean = false
    override val where: String = memory.where

    override fun read(name: String): String? = memory.read(name) ?: if (kept(name)) storage.get(KEY + name) else null

    override fun write(
        name: String,
        value: String,
    ) {
        if (kept(name) && (name != AccountState.TOKEN_NAME || value == AccountClient.COOKIE_SESSION)) {
            memory.delete(name)
            storage.set(KEY + name, value)
        } else {
            memory.write(name, value)
        }
    }

    override fun delete(name: String) {
        memory.delete(name)
        if (kept(name)) storage.remove(KEY + name)
    }

    private fun kept(name: String) = name in KEPT

    private companion object {
        const val KEY = "spawnkit.account."
        val KEPT = setOf(AccountState.SERVER_NAME, AccountState.TOKEN_NAME, AccountState.PROFILE_NAME, CreatorMode.NAME)
    }
}
