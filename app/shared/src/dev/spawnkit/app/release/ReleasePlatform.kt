package dev.spawnkit.app.release

import androidx.compose.runtime.Composable

/** Host services for saving a standalone web game. */
interface ReleasePlatform {
    val available: Boolean

    /** Saves a standalone web ZIP. Returns false when the creator dismisses the system picker. */
    suspend fun exportWeb(
        suggestedName: String,
        packageJson: String,
    ): Boolean
}

@Composable
expect fun rememberReleasePlatform(): ReleasePlatform

internal object UnsupportedReleasePlatform : ReleasePlatform {
    override val available = false

    override suspend fun exportWeb(
        suggestedName: String,
        packageJson: String,
    ): Boolean = error("Open the project in the Android or desktop builder to save a web ZIP.")
}
