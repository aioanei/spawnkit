package dev.spawnkit.app.assistant

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.spawnkit.app.account.BrowserSessionStore
import dev.spawnkit.app.account.BrowserStorage

/**
 * The web Studio keeps the account sign-in across reloads (the session itself is an HttpOnly cookie); AI model keys
 * stay in memory only, and the assistant says so.
 */
@Composable
actual fun rememberSecretStore(): SecretStore = remember { BrowserSessionStore(PageStorage) }

private object PageStorage : BrowserStorage {
    override fun get(key: String): String? =
        js("(function (k) { try { return globalThis.localStorage.getItem(k); } catch (e) { return null; } })")(key) as String?

    override fun set(
        key: String,
        value: String,
    ) {
        js("(function (k, v) { try { globalThis.localStorage.setItem(k, v); } catch (e) {} })")(key, value)
    }

    override fun remove(key: String) {
        js("(function (k) { try { globalThis.localStorage.removeItem(k); } catch (e) {} })")(key)
    }
}
