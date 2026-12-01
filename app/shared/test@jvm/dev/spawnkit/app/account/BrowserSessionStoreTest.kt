package dev.spawnkit.app.account

import dev.spawnkit.ai.AccountClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The web Studio's account storage: the sign-in survives a reload, but no real token or AI key reaches the browser. */
class BrowserSessionStoreTest {
    private val page = mutableMapOf<String, String>()
    private val storage =
        object : BrowserStorage {
            override fun get(key: String) = page[key]

            override fun set(
                key: String,
                value: String,
            ) {
                page[key] = value
            }

            override fun remove(key: String) {
                page.remove(key)
            }
        }

    @Test
    fun aCookieSessionAndWhoIsSignedInSurviveAReload() {
        BrowserSessionStore(storage).apply {
            write(AccountState.SERVER_NAME, "https://noslopify.com")
            write(AccountState.TOKEN_NAME, AccountClient.COOKIE_SESSION)
            write(AccountState.PROFILE_NAME, """{"id":1,"displayName":"Ada","plan":"free"}""")
        }

        val reloaded = BrowserSessionStore(storage)
        assertEquals("https://noslopify.com", reloaded.read(AccountState.SERVER_NAME))
        assertEquals(AccountClient.COOKIE_SESSION, reloaded.read(AccountState.TOKEN_NAME))
        assertEquals("""{"id":1,"displayName":"Ada","plan":"free"}""", reloaded.read(AccountState.PROFILE_NAME))
    }

    @Test
    fun realTokensAndModelKeysStayInMemory() {
        val store = BrowserSessionStore(storage)
        store.write(AccountState.TOKEN_NAME, "a-real-session-token")
        store.write("anthropic-key", "sk-test")

        assertEquals("a-real-session-token", store.read(AccountState.TOKEN_NAME))
        assertFalse(page.values.any { "a-real-session-token" in it || "sk-test" in it })
        assertNull(BrowserSessionStore(storage).read("anthropic-key"))
        assertFalse(store.persistent, "model keys are still kept only until the tab closes")
    }

    @Test
    fun signingOutClearsTheBrowser() {
        val store = BrowserSessionStore(storage)
        store.write(AccountState.TOKEN_NAME, AccountClient.COOKIE_SESSION)
        store.write(AccountState.PROFILE_NAME, "{}")
        store.delete(AccountState.TOKEN_NAME)
        store.delete(AccountState.PROFILE_NAME)

        assertTrue(page.isEmpty())
    }
}
