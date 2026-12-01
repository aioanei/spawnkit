package dev.spawnkit.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.app.editor.StudioIcon
import dev.spawnkit.app.editor.ToolIcon
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Drawn icons replace colour emoji and warning glyphs in the grayscale builder (C19). */
@OptIn(ExperimentalTestApi::class)
class StudioIconTest {
    @Test
    fun theBuilderHasDrawnIconsForTheFormerEmoji() {
        val names = ToolIcon.entries.map { it.name }
        listOf("Sparkle", "Paperclip", "ArrowRight", "Restart", "Warning", "ChevronLeft", "ChevronRight")
            .forEach { assertTrue(it in names, "missing icon $it") }
    }

    @Test
    fun everyIconDrawsInkPixels() =
        runDesktopComposeUiTest(width = 40 * ToolIcon.entries.size, height = 40) {
            setContent {
                androidx.compose.foundation.layout.Row {
                    ToolIcon.entries.forEach { icon ->
                        Box(Modifier.size(40.dp).background(Color.Black).testTag(icon.name), contentAlignment = Alignment.Center) {
                            CompositionLocalProvider(LocalContentColor provides Color.White) { StudioIcon(icon) }
                        }
                    }
                }
            }
            waitForIdle()
            ToolIcon.entries.forEach { icon ->
                val image = onNodeWithTag(icon.name).captureToImage().toAwtImage() as BufferedImage
                var ink = 0
                for (x in 0 until image.width) for (y in 0 until image.height) if (image.getRGB(x, y) and 0xFF > 128) ink++
                assertTrue(ink >= 12, "$icon drew $ink ink pixels")
            }
        }

    @Test
    fun statusWarningsUseADrawnIconWithText() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val state = EditorState()
            setContent { EditorScreen(state) }
            state.message = "The file could not be opened"
            waitForIdle()
            onNodeWithTag("status").assertTextContains("could not be opened", substring = true)
            onNodeWithContentDescription("Warning").assertExists()
            val text = onNodeWithTag("status").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            assertFalse(text.joinToString().contains("⚠"), "the glyph is replaced by the drawn icon")
        }
}
