package dev.spawnkit.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Keeps builder screens on the grayscale theme (C19): controls come from `dev.spawnkit.app.ui`, panels carry no
 * tonal tint, and colours come from `StudioTheme` rather than literals or colour emoji.
 */
class ThemeGuardTest {
    private val root: File = listOf(File("src"), File("app/shared/src")).first { it.isDirectory }.absoluteFile.parentFile

    private val sources: List<File> =
        root
            .listFiles { file -> file.isDirectory && file.name.startsWith("src") }
            .orEmpty()
            .flatMap { dir -> dir.walk().filter { it.extension == "kt" }.toList() }

    private fun File.key(): String = relativeTo(root).invariantSeparatorsPath

    private fun offenders(test: (String) -> Boolean): Set<String> =
        sources.filter { file -> file.readLines().any(test) }.map { it.key() }.toSet()

    @Test
    fun materialControlsAreOnlyUsedThroughTheStudioWrappers() {
        val names = listOf("Button", "OutlinedButton", "TextButton", "FilterChip")
        val found =
            offenders { line -> names.any { line.trim() == "import androidx.compose.material3.$it" } } -
                "src/dev/spawnkit/app/ui/Controls.kt"
        assertEquals(emptySet(), found, "import the dev.spawnkit.app.ui controls instead")
    }

    @Test
    fun panelsCarryNoTonalTint() {
        assertEquals(emptySet(), offenders { "tonalElevation" in it })
    }

    @Test
    fun colourLiteralsStayInTheTheme() {
        val allowed =
            setOf(
                "src/dev/spawnkit/app/StudioTheme.kt",
                // Game content colours the creator picks from, not chrome.
                "src/dev/spawnkit/app/editor/Inspector.kt",
                // Pending: commit 8 of the C19 plan moves these to theme tokens.
                "src/dev/spawnkit/app/editor/RulesPanel.kt",
                "src/dev/spawnkit/app/persistence/NewGamePicker.kt",
            )
        val found = offenders { "Color(0x" in it || Regex("""Color\.(White|Black|Red|Green|Blue|Yellow|Gray)""").containsMatchIn(it) }
        assertEquals(emptySet(), found - allowed, "use MaterialTheme.colorScheme or Grayscale tokens")
    }

    @Test
    fun noColourEmojiInTheBuilder() {
        // Pending: commit 2 of the C19 plan replaces these with drawn icons.
        val allowed =
            setOf(
                "src/dev/spawnkit/app/assistant/AssistantPanel.kt",
                "src/dev/spawnkit/app/persistence/NewGamePicker.kt",
            )
        val emoji = Regex("[\\x{2728}\\x{1F300}-\\x{1FAFF}]")
        val found = offenders { emoji.containsMatchIn(it) }
        assertEquals(emptySet(), found - allowed, "draw an icon instead of a colour emoji")
    }

    @Test
    fun theGuardSeesTheBuilderSources() {
        assertTrue(sources.size > 40, "found ${sources.size} sources under $root")
    }
}
