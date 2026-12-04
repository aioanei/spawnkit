package dev.spawnkit.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.spawnkit.app.assistant.SecretStore

/** The two ways to create (#139): with the AI wizard and assistant, or by hand with AI kept out of the way. */
enum class CreatorMode(
    /** Stored value. */
    val id: String,
) {
    /** "Make a game with AI": the AI tab first; the first run opens the wizard, and the Project menu offers it. */
    WithAi("ai"),

    /** "Build it myself": no AI tab, a small Ask AI button, and a guided first level. */
    Plain("plain"),
    ;

    companion object {
        /** Name under which the choice is kept in the [SecretStore] (the web keeps it in the page's storage). */
        const val NAME: String = "spawnkit-creator-mode"

        /** The mode stored as [id], or `null`. */
        fun of(id: String?): CreatorMode? = entries.firstOrNull { it.id == id }
    }
}

/** The creator's chosen [CreatorMode], remembered in [secrets]; `null` until they choose on first run. */
@Stable
class CreatorModeState(
    private val secrets: SecretStore,
) {
    var mode by mutableStateOf(CreatorMode.of(secrets.read(CreatorMode.NAME)))
        private set

    /** Whether the builder hides AI by default. */
    val plain: Boolean get() = mode == CreatorMode.Plain

    /** Chooses and remembers [mode]. */
    fun choose(mode: CreatorMode) {
        this.mode = mode
        secrets.write(CreatorMode.NAME, mode.id)
    }
}

/** The creator mode of the builder being shown, or `null` outside one. */
val LocalCreatorMode = staticCompositionLocalOf<CreatorModeState?> { null }
