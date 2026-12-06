package dev.spawnkit.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.sp
import dev.spawnkit.app.ui.AiText
import dev.spawnkit.app.ui.Button
import dev.spawnkit.render.Grayscale
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertTrue

/** AI text carries the silver gradient, and primary buttons are shaded from top to bottom (good_ideas #11). */
@OptIn(ExperimentalTestApi::class)
class AiStyleUiTest {
    private fun BufferedImage.brightness(
        x: Int,
        y: Int,
    ): Int = getRGB(x, y).let { ((it shr 16) and 255) + ((it shr 8) and 255) + (it and 255) }

    @Test
    fun aiTextBrightensFromSilverToWhite() =
        runDesktopComposeUiTest(width = 600, height = 200) {
            setContent {
                StudioTheme {
                    Box(Modifier.background(Grayscale.Base)) {
                        AiText(
                            "IIIIIIIIIIIIIIIIIIII",
                            Modifier.testTag("ai"),
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp),
                        )
                    }
                }
            }
            val image = onNodeWithTag("ai").captureToImage().toAwtImage() as BufferedImage

            // The brightest pixel of the first and last tenth of the text.
            fun peak(
                from: Int,
                to: Int,
            ) = (from until to).maxOf { x -> (0 until image.height).maxOf { y -> image.brightness(x, y) } }
            val left = peak(0, image.width / 10)
            val right = peak(image.width * 9 / 10, image.width)
            assertTrue(right > left + 60, "the text is brighter at its end ($right) than its start ($left)")
        }

    @Test
    fun primaryButtonsAreShadedTopToBottom() =
        runDesktopComposeUiTest(width = 300, height = 200) {
            setContent { StudioTheme { Button({}, Modifier.testTag("button")) { Text("Play") } } }
            val image = onNodeWithTag("button").captureToImage().toAwtImage() as BufferedImage
            val x = 6
            val top = (0 until image.height / 2).maxOf { image.brightness(x, it) }
            val bottom = (image.height / 2 until image.height).filter { image.brightness(x, it) > 300 }.minOf { image.brightness(x, it) }
            assertTrue(top > bottom, "the fill is lighter at the top ($top) than at the bottom ($bottom)")
        }
}
