package dev.spawnkit.app

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import java.awt.image.BufferedImage
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The stage around the game (C19): base padding, a 1 dp frame and four corner marks that leave while playing. */
@OptIn(ExperimentalTestApi::class)
class StageUiTest {
    private val base = 0xFF121212.toInt()
    private val ink = 0xFFF5F5F5.toInt()

    private fun ComposeUiTest.margins(): List<Dp> {
        val stage = onNodeWithTag("stage").getBoundsInRoot()
        val game = onNodeWithTag("viewport").getBoundsInRoot()
        return listOf(game.left - stage.left, game.top - stage.top, stage.right - game.right, stage.bottom - game.bottom)
    }

    /** The stage's pixel at the outer corner of the top-left mark, which sits 5 dp outside the game. */
    private fun ComposeUiTest.markPixel(): Int {
        val stage = onNodeWithTag("stage").getBoundsInRoot()
        val game = onNodeWithTag("viewport").getBoundsInRoot()
        val image = onNodeWithTag("stage").captureToImage().toAwtImage() as BufferedImage
        val x = (game.left - stage.left - 4.dp).value.roundToInt()
        val y = (game.top - stage.top - 4.dp).value.roundToInt()
        return image.getRGB(x, y)
    }

    @Test
    fun theDesktopStageFramesTheGameWithCornerMarks() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val state = EditorState()
            setContent { EditorScreen(state) }
            waitForIdle()
            margins().forEach { assertTrue(it >= 20.dp - 0.5.dp, "stage margin $it") }
            val image = onNodeWithTag("stage").captureToImage().toAwtImage() as BufferedImage
            assertEquals(base, image.getRGB(2, 2), "the stage is the workspace colour")
            assertEquals(ink, markPixel(), "the top-left corner mark")

            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(100)
            assertEquals(base, markPixel(), "no corner marks while playing")
            onNodeWithTag("stop").performClick()
            mainClock.autoAdvance = true
        }

    @Test
    fun thePhoneStageUsesTheNarrowPadding() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            setContent { EditorScreen(EditorState()) }
            waitForIdle()
            // 18 dp of stage padding plus the 1 dp frame line.
            margins().forEach { assertTrue(it in 18.5.dp..19.5.dp, "stage margin $it") }
            assertEquals(ink, markPixel())
        }
}
