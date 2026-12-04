package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Background music (#147) in the builder, on phone and desktop: the Music piece, its step grid, undo and Listen. */
@OptIn(ExperimentalTestApi::class)
class MusicUiTest {
    private fun ComposeUiTest.tap(tag: String) {
        val node = onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        node.performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.has(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun EditorState.track(name: String) =
        scene.objects
            .single { it.component("gameplay:music") != null }
            .component("gameplay:music")!!
            .values[name]

    @Test
    fun aPhoneCreatorWritesATune() = check(compact = true)

    @Test
    fun aDesktopCreatorWritesATune() = check(compact = false)

    private fun check(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            showPalette()
            tap("kit-cat:Items")
            tap("kit:music")
            state.selection =
                state.scene.objects
                    .single { it.component("gameplay:music") != null }
                    .id
            waitForIdle()
            if (has("tab:Object")) tap("tab:Object")
            assertTrue(has("music-grid"), "the Music piece shows its step grid")
            assertTrue(!has("field:${state.selection}/gameplay:music/melody"), "tracks as text are advanced options")

            tap("music-step:melody:1")
            tap("music-choice:melody:2")
            assertEquals("123.5.8.6.5.3.5.", state.track("melody"), "step 2 of the melody is now note 2")
            tap("music-step:drums:3")
            tap("music-choice:drums:k")
            assertEquals("k.hks.h.k.k.s.h.", state.track("drums"))
            assertTrue(
                onAllNodesWithText("K", useUnmergedTree = true).fetchSemanticsNodes().size == 4,
                "steps show their drum as a letter, not only a colour",
            )
            state.undo()
            assertEquals("k.h.s.h.k.k.s.h.", state.track("drums"), "each step is one undo")

            tap("music-listen")
            assertTrue(onAllNodesWithText("Stop listening").fetchSemanticsNodes().isNotEmpty())
            screenshot(if (compact) "music-phone" else "music-desktop")
            tap("music-listen")
        }

    private fun ComposeUiTest.screenshot(name: String) {
        val file =
            java.io
                .File("build/screenshots")
                .apply { mkdirs() }
                .resolve("$name.png")
        javax.imageio.ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", file)
    }
}
