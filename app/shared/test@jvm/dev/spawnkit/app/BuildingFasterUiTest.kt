package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.app.persistence.ProjectSession
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.OperationResult
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Bundle B in the builder (#135), on phone and desktop: painting a row of bricks with one drag and erasing part of it,
 * copying an object into another scene, playing from a tapped spot, and showing boxes while playing.
 */
@OptIn(ExperimentalTestApi::class)
class BuildingFasterUiTest {
    private fun ComposeUiTest.tap(tag: String) {
        val node = onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        node.performClick()
        waitForIdle()
    }

    /** Drags across the middle of the scene, [from] and [to] pixels from its centre. */
    private fun ComposeUiTest.drag(
        from: Float,
        to: Float,
    ) {
        onNodeWithTag("viewport").performTouchInput {
            down(center + Offset(from, 0f))
            moveTo(center + Offset((from + to) / 2, 0f))
            moveTo(center + Offset(to, 0f))
            up()
        }
        waitForIdle()
    }

    /** The phone's object menu when the builder has one, else the More menu. */
    private fun ComposeUiTest.openMenu() =
        tap(if (onAllNodesWithTag("object-menu").fetchSemanticsNodes().isNotEmpty()) "object-menu" else "more-menu")

    private fun EditorState.named(prefix: String) = scene.objects.filter { it.name.startsWith(prefix) }

    @Test
    fun aPhoneCreatorPaintsCopiesAndPlaysFromHere() = check(compact = true)

    @Test
    fun aDesktopCreatorPaintsCopiesAndPlaysFromHere() = check(compact = false)

    @Test
    fun aPhoneCreatorMovesAnObjectToAnotherScene() = moveToScene(compact = true)

    @Test
    fun aDesktopCreatorMovesAnObjectToAnotherScene() = moveToScene(compact = false)

    private fun moveToScene(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val session = ProjectSession(TestProjectFiles())
            val state = session.state
            val source = state.sceneId
            val group = assertIs<OperationResult.Applied>(state.apply(EditOperation.AddObject(source, "Group"))).createdIds.single()
            val coin = assertIs<OperationResult.Applied>(state.apply(EditOperation.AddObject(source, "Coin", group))).createdIds.single()
            val level = assertIs<OperationResult.Applied>(state.apply(EditOperation.AddScene("Level 2"))).createdIds.single()
            state.select(coin)
            state.copySelection()
            val before = state.project
            setContent { StudioTheme { EditorScreen(state, projectSession = session) } }

            openMenu()
            tap("move-object-to-scene")
            onNodeWithTag("move-object-dialog").screenshot(if (compact) "move-to-scene-phone.png" else "move-to-scene-desktop.png")
            tap("move-object-cancel")
            assertEquals(before, state.project)

            openMenu()
            tap("move-object-to-scene")
            tap("move-object-to-scene:$level")
            assertNull(state.project.scene(source)?.find(coin))
            assertEquals(level, state.sceneId)
            assertEquals(coin, state.selection)
            assertNull(assertNotNull(state.scene.find(coin)).parent)
            assertTrue(state.canPaste)

            tap("undo")
            assertEquals(before, state.project)
            tap("redo")
            assertNotNull(state.scene.find(coin))

            state.loadProject(before)
            assertFalse(state.canPaste, "a newly opened project starts with an empty clipboard")
        }

    private fun check(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            showPalette()
            tap("kit-cat:Tiles")
            tap("brush:paint")
            tap("kit:brick")
            assertNotNull(onNodeWithTag("mode-banner"))
            // Two fingers zoom the view as usual instead of painting.
            val camera = state.camera
            val zoom = camera.zoom
            onNodeWithTag("viewport").performTouchInput {
                down(0, center + Offset(-40f, 0f))
                down(1, center + Offset(40f, 0f))
                moveTo(1, center + Offset(10f, 0f))
                up(1)
                up(0)
            }
            waitForIdle()
            assertTrue(state.named("Brick").isEmpty(), "two fingers do not paint")
            assertTrue(state.camera.zoom < zoom, "a pinch zooms out while painting: ${state.camera.zoom}")
            state.camera = camera
            waitForIdle()
            drag(-100f, 100f)
            val bricks = state.named("Brick")
            assertEquals(1, bricks.size, "one drag paints one row as one object")
            val width = bricks.single().component("graphics:sprite")!!.values["width"] as Double
            assertTrue(width >= 4.0, "the row spans the drag: $width")
            screenshot(if (compact) "brush-phone.png" else "brush-desktop.png")

            tap("brush:erase")
            drag(-10f, 10f)
            assertEquals(2, state.named("Brick").size, "erasing the middle leaves two rows")
            state.undo()
            assertEquals(1, state.named("Brick").size, "one undo puts the erased cells back")
            tap("mode-done")
            assertNull(state.brush)

            // Copy the bricks into a new scene.
            state.select(bricks.single().id)
            openMenu()
            tap("copy")
            val level = assertIs<OperationResult.Applied>(state.apply(EditOperation.AddScene("Level 2"))).createdIds.single()
            state.sceneId = level
            waitForIdle()
            openMenu()
            tap("paste")
            assertEquals(1, state.named("Brick").size, "the bricks arrived in Level 2")
            assertNotNull(state.selection)

            // Play from here: the player starts where the creator taps.
            tap("kit-cat:Characters")
            tap("kit:hero-side")
            openMenu()
            tap("play-from-here")
            val centre = state.camera.centerX
            drag(-60f, 60f)
            assertNull(state.play, "a drag moves the view instead of starting Play")
            assertTrue(state.camera.centerX != centre, "the drag panned")
            mainClock.autoAdvance = false
            onNodeWithTag("viewport").performTouchInput {
                down(center + Offset(96f, -96f))
                up()
            }
            mainClock.advanceTimeBy(50)
            val session = assertNotNull(state.play, "the tap starts Play")
            val hero =
                state.engine.gameplay
                    .tagged(session.scene.world, "player")
                    .single()
            val at = session.scene.world.get(hero, state.engine.graphics.transform)!!
            assertTrue(abs(at.x - state.camera.centerX - 2.0) < 0.5, "the hero starts at the tap: ${at.x}")
            tap("show-boxes")
            assertTrue(state.showBoxes)
            val stop = onNodeWithTag("stop").getBoundsInRoot()
            assertTrue(stop.right <= (if (compact) 412 else 1440).dp, "Stop fits beside Boxes: it ends at ${stop.right}")
            mainClock.advanceTimeBy(100)
            screenshot(if (compact) "boxes-phone.png" else "boxes-desktop.png")
            onNodeWithTag("stop").performClick()
            mainClock.advanceTimeBy(100)
            mainClock.autoAdvance = true
        }

    private fun EditorState.select(id: String) {
        selection = id
    }

    private fun ComposeUiTest.screenshot(name: String) = onRoot().screenshot(name)

    private fun SemanticsNodeInteraction.screenshot(name: String) {
        val file =
            java.io
                .File("build/screenshots")
                .apply { mkdirs() }
                .resolve(name)
        javax.imageio.ImageIO.write(captureToImage().toAwtImage(), "png", file)
    }
}
