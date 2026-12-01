package dev.spawnkit.app

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() =
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "SpawnKit",
        ) {
            // SPAWNKIT_SERVER points the builder at another server, such as a local one for development.
            App(serverAddress = System.getenv("SPAWNKIT_SERVER")?.trim()?.ifEmpty { null })
        }
    }
