@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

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
    override fun get(key: String): String? = storageGet(key)

    override fun set(
        key: String,
        value: String,
    ) = storageSet(key, value)

    override fun remove(key: String) = storageRemove(key)
}

private fun storageGet(key: String): String? = js("{ try { return globalThis.localStorage.getItem(key); } catch (e) { return null; } }")

private fun storageSet(
    key: String,
    value: String,
): Unit = js("{ try { globalThis.localStorage.setItem(key, value); } catch (e) {} }")

private fun storageRemove(key: String): Unit = js("{ try { globalThis.localStorage.removeItem(key); } catch (e) {} }")
