package dev.spawnkit.app

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals

/** The chosen colour swatch has a two-tone ring (C19): ink, then a gap of the workspace colour, so white still reads. */
@OptIn(ExperimentalTestApi::class)
class SwatchUiTest {
    @Test
    fun theChosenSwatchHasAnInkRingAndAGap() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val state = EditorState()
            setContent { EditorScreen(state) }
            onNodeWithTag("add:Box").performScrollTo().performClick()
            waitForIdle()
            val box = checkNotNull(state.selection)
            val swatch = onNodeWithTag("swatch:$box/graphics:shape/color:ff4caf50").performScrollTo()
            val image = swatch.captureToImage().toAwtImage() as BufferedImage
            val middle = image.height / 2
            assertEquals(0xFFF5F5F5.toInt(), image.getRGB(1, middle), "ink ring")
            assertEquals(0xFF121212.toInt(), image.getRGB(3, middle), "gap of the workspace colour")
            assertEquals(0xFF4CAF50.toInt(), image.getRGB(image.width / 2, middle), "the colour itself")
        }
}
