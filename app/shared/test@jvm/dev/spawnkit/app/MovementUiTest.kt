package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.kit.SheetRows
import dev.spawnkit.graphics.ViewMode
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@OptIn(ExperimentalTestApi::class)
class MovementUiTest {
    @Test
    fun aPhoneCreatorBuildsATopDownRoom() = check(compact = true)

    @Test
    fun aDesktopCreatorBuildsATopDownRoom() = check(compact = false)

    private fun ComposeUiTest.scrollAndClick(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    private fun check(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            showPalette()
            scrollAndClick("kit-view:TopDown")
            scrollAndClick("kit-cat:Tiles")
            scrollAndClick("kit:grass-floor")
            scrollAndClick("kit-cat:Characters")
            scrollAndClick("kit:hero-top")
            val hero = assertNotNull(state.selection)
            scrollAndClick("kit-cat:Tiles")
            scrollAndClick("kit:wall")
            val wall = assertNotNull(state.selection)
            onNodeWithTag(if (compact) "tab:Object" else "panel:Properties").performClick()
            repeat(4) { scrollAndClick("inc:$wall/graphics:transform/x") }
            // The 1 × 1 wall starts on the tile brush's grid, at 0.5 (#135), and four steps of 0.5 move it to 2.5.
            assertEquals(
                2.5,
                state.scene
                    .find(wall)
                    ?.component("graphics:transform")
                    ?.values
                    ?.get("x"),
            )

            val camera = state.scene.objects.single { it.component("graphics:camera") != null }
            if (compact) onNodeWithTag("tab:Scene").performClick()
            scrollAndClick("object:${camera.name}")
            onNodeWithTag(if (compact) "tab:Object" else "panel:Properties").performClick()
            scrollAndClick("choice:${camera.id}/graphics:camera/view:depth")

            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(300)
            val session = assertNotNull(state.play)
            val entity = assertNotNull(session.scene.entity(hero))
            val world = session.scene.world
            assertEquals(ViewMode.Depth, state.frame(session.scene).camera?.mode)
            if (compact) {
                val right = onNodeWithTag("control:${StandardActions.RIGHT}")
                right.performTouchInput { down(center) }
                mainClock.advanceTimeBy(2_000)
                right.performTouchInput { up() }
            } else {
                val viewport = onNodeWithTag("viewport")
                viewport.performKeyInput { keyDown(Key.DirectionRight) }
                mainClock.advanceTimeBy(2_000)
                viewport.performKeyInput { keyUp(Key.DirectionRight) }
            }
            assertEquals(1.5, assertNotNull(world.get(entity, state.engine.graphics.transform)).x, 1e-6, "the wall stops the hero")
            assertEquals(SheetRows.TOP_RIGHT.toLong(), world.get(entity, state.engine.graphics.sprite)?.row)
            val output = File("build/screenshots").apply { mkdirs() }
            val name = if (compact) "movement-phone.png" else "movement-desktop.png"
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", output.resolve(name))
            onNodeWithTag("stop").performClick()
            mainClock.advanceTimeBy(100)
            mainClock.autoAdvance = true
        }
}
