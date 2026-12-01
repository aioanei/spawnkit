package dev.spawnkit.app

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The left column of the grayscale builder (C19): its width, the Add objects grid and the selected rows. */
@OptIn(ExperimentalTestApi::class)
class StudioRowsUiTest {
    private fun ComposeUiTest.tap(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    @Test
    fun theSelectedSceneAndObjectAreAnnouncedAsSelected() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val state = EditorState()
            setContent { EditorScreen(state) }
            onNodeWithTag("scene:Main scene").assertIsSelected()
            tap("add:Player")
            tap("add:Coin")
            onNodeWithTag("object:Coin").performScrollTo().assertIsSelected()
            onNodeWithTag("object:Player").assertIsNotSelected()
            tap("object:Player")
            onNodeWithTag("object:Player").assertIsSelected()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File("build/screenshots").resolve("c19-rows-desktop.png"))
        }

    @Test
    fun theColumnIs208DpWithAnEvenAddObjectsGrid() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val state = EditorState()
            setContent { EditorScreen(state) }
            val column = onNodeWithTag("scene-tools").getBoundsInRoot()
            assertEquals(208f, (column.right - column.left).value, 1f)
            val box = onNodeWithTag("add:Box").getBoundsInRoot()
            val circle = onNodeWithTag("add:Circle").getBoundsInRoot()
            val platform = onNodeWithTag("add:Platform").performScrollTo().getBoundsInRoot()
            assertEquals(box.top, circle.top, "two to a row")
            assertTrue(platform.top > box.top, "the third starts the next row")
            assertTrue(abs((box.right - box.left).value - (circle.right - circle.left).value) < 1f, "even cells")
            assertTrue(box.bottom - box.top >= 48.dp)
            tap("kit-cat:Tiles")
            tap("kit:grass-floor")
            assertTrue(state.scene.objects.any { it.name == "Grass floor" }, "kit pieces still add from the narrow column")
        }

    @Test
    fun theSceneToolsHideAndComeBackFromChevrons() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            setContent { EditorScreen(EditorState()) }
            onNodeWithContentDescription("Hide scene tools").performClick()
            waitForIdle()
            onNodeWithTag("scene-tools").assertDoesNotExist()
            onNodeWithContentDescription("Show scene tools").performClick()
            waitForIdle()
            onNodeWithTag("scene-tools").assertExists()
        }
}
