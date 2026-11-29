@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package dev.spawnkit.app

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val entry = query("studio")
    val preview = query("play")
    val template = query("template")
    val server = serverAddress()
    ComposeViewport(viewportContainerId = "studio-mount") {
        if (preview != null) {
            BrowserExample(preview, touch = hasTouchScreen())
        } else {
            BrowserStudio(entry.orEmpty(), templateId = template, serverAddress = server)
        }
        SideEffect { studioReady() }
    }
}

private fun query(name: String): String? = js("new URLSearchParams(location.search).get(name)")

private fun serverAddress(): String? = js("document.getElementById('studio-mount').dataset.server || null")

private fun hasTouchScreen(): Boolean = js("navigator.maxTouchPoints > 0")

private fun studioReady(): Unit = js("document.getElementById('studio-loading').hidden = true")
