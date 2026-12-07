package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import dev.spawnkit.app.assistant.MemorySecretStore
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.gameplay.StandardActions
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Kit shelf (C20): a creator builds a small level from ready-made pieces, on a phone and on a desktop. */
@OptIn(ExperimentalTestApi::class)
class KitUiTest {
    private fun ComposeUiTest.tap(tag: String) {
        val node = onNodeWithTag(tag)
        node.performScrollTo()
        node.performClick()
        waitForIdle()
    }

    @Test fun aPhoneCreatorBuildsALevelFromTheKit() = check(compact = true)

    @Test fun aDesktopCreatorBuildsALevelFromTheKit() = check(compact = false)

    @Test
    fun theShelfKeepsItsViewAndCategoryAcrossPlay() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(EditorState()) } }
            showPalette()
            tap("kit-view:Side")
            tap("kit-cat:Enemies")
            assertEquals(1, onAllNodesWithTag("kit:slime").fetchSemanticsNodes().size)

            // Play hides the tools on a phone; coming back should not send the creator back to Characters.
            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(500)
            onNodeWithTag("stop").performClick()
            mainClock.advanceTimeBy(500)

            assertEquals(1, onAllNodesWithTag("kit:slime").fetchSemanticsNodes().size, "still on Enemies")
            assertEquals(0, onAllNodesWithTag("kit:slime-top").fetchSemanticsNodes().size, "still filtered to Side")
        }

    @Test
    fun kitLabelsFitTheirTilesOnADesktop() = checkKitLabels(1f)

    @Test
    fun kitLabelsFitTheirTilesAtDoubleTextSize() = checkKitLabels(2f)

    private fun checkKitLabels(fontScale: Float) =
        runDesktopComposeUiTest(width = 1440, height = 900) {
            val secrets = MemorySecretStore()
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                    MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(EditorState(), secrets = secrets) }
                }
            }
            val cut = mutableListOf<String>()
            for (category in dev.spawnkit.gameplay.kit.KitCategory.entries) {
                tap("kit-cat:${category.name}")
                for (piece in dev.spawnkit.gameplay.kit.PixelKit.pieces
                    .filter { it.category == category }) {
                    val label = onNode(hasText(piece.name) and hasAnyAncestor(hasTestTag("kit:${piece.id}")), useUnmergedTree = true)
                    val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                    label
                        .fetchSemanticsNode()
                        .config[SemanticsActions.GetTextLayoutResult]
                        .action
                        ?.invoke(layouts)
                    val layout = layouts.single()
                    val text = piece.name
                    // Cut means an ellipsis, or a line that ends inside a word ("Checkpo / int").
                    val ellipsized =
                        (0 until layout.lineCount).any { layout.isLineEllipsized(it) } ||
                            layout.getLineEnd(layout.lineCount - 1, visibleEnd = true) < text.length
                    val brokenWord =
                        (0 until layout.lineCount - 1).any {
                            val end = layout.getLineEnd(it)
                            end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()
                        }
                    if (layout.hasVisualOverflow || ellipsized || brokenWord) cut += text
                }
            }
            assertTrue(cut.isEmpty(), "labels cut off in the 208 dp column: $cut")
            if (fontScale == 2f) {
                tap("kit-cat:Characters")
                screenshot("kit-labels-large-text.png")
            }
        }

    @Test
    fun theViewFilterHidesTopDownPieces() =
        runDesktopComposeUiTest(width = 1440, height = 900) {
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(EditorState()) } }
            tap("kit-cat:Characters")
            assertEquals(1, onAllNodesWithTag("kit:hero-top").fetchSemanticsNodes().size, "All shows top-down pieces")
            tap("kit-view:Side")
            assertEquals(0, onAllNodesWithTag("kit:hero-top").fetchSemanticsNodes().size)
            assertEquals(1, onAllNodesWithTag("kit:hero-side").fetchSemanticsNodes().size)
            tap("kit-view:TopDown")
            assertEquals(1, onAllNodesWithTag("kit:hero-top").fetchSemanticsNodes().size)
            assertEquals(0, onAllNodesWithTag("kit:hero-side").fetchSemanticsNodes().size)
        }

    /** The world box of the first object named [name]: x, y, width and height of its sprite. */
    private fun EditorState.box(name: String): List<Double> =
        scene.objects.first { it.name.startsWith(name) }.let {
            val at = it.component("graphics:transform")!!.values
            val sprite = it.component("graphics:sprite")!!.values
            listOf(at["x"] as Double, at["y"] as Double, sprite["width"] as Double, sprite["height"] as Double)
        }

    @Test
    fun waterPlacedAfterTheHeroStepsAwayFromIt() =
        runDesktopComposeUiTest(width = 1440, height = 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            tap("kit-view:Side")
            tap("kit-cat:Characters")
            tap("kit:hero-side")
            tap("kit-cat:Tiles")
            tap("kit:water")
            val (heroX, heroY, heroWidth) = state.box("Side-view hero")
            val (waterX, waterY, waterWidth) = state.box("Water")
            // Water is a tile, so it sits on the tile brush's grid (#135): its top edge is on a whole unit, beside the hero.
            assertEquals(kotlin.math.round(heroY), waterY - 0.5, "the water lines up with the brush grid at the hero's height")
            assertTrue(waterX - waterWidth / 2 > heroX + heroWidth / 2, "the water steps right, clear of the hero: $waterX vs $heroX")
        }

    @Test
    fun aHeroPlacedAfterWaterAndTheFlagDoesNotLandOnThem() =
        runDesktopComposeUiTest(width = 1440, height = 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            tap("kit-view:Side")
            tap("kit-cat:Tiles")
            tap("kit:water")
            tap("kit-cat:Items")
            tap("kit:flag")
            tap("kit-cat:Characters")
            tap("kit:hero-side")

            fun apart(
                a: String,
                b: String,
            ) {
                val (ax, _, aw) = state.box(a)
                val (bx, _, bw) = state.box(b)
                assertTrue(ax + aw / 2 < bx - bw / 2 || bx + bw / 2 < ax - aw / 2, "$a at $ax and $b at $bx do not overlap")
            }
            apart("Flag", "Water")
            apart("Side-view hero", "Water")
            apart("Side-view hero", "Flag")
        }

    @Test
    fun groundPlacedAfterTheHeroLiesUnderIt() =
        runDesktopComposeUiTest(width = 1440, height = 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            tap("kit-view:Side")
            tap("kit-cat:Characters")
            tap("kit:hero-side")
            val hero = assertNotNull(state.selection)
            tap("kit-cat:Tiles")
            tap("kit:grass-ground")
            val (heroX, heroY, _, heroHeight) = state.box("Side-view hero")
            val (groundX, groundY, _, groundHeight) = state.box("Grass")
            // The ground does not step: it goes at the centre of the view, lowered half a unit onto the brush grid (#135).
            assertEquals(heroX to heroY + 0.5, groundX to groundY, "the ground goes under the centre of the view")

            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(1_000)
            val session = assertNotNull(state.play)
            val entity = assertNotNull(session.scene.entity(hero))

            fun y() = assertNotNull(session.scene.world.get(entity, state.engine.graphics.transform)).y
            val top = groundY - groundHeight / 2
            assertTrue(abs(y() + heroHeight / 2 - top) < 0.01, "after a second the hero stands on the ground: ${y()} vs top $top")
            val rested = y()
            mainClock.advanceTimeBy(500)
            assertTrue(abs(y() - rested) < 1e-6, "and rests there")
            assertNull(state.playProblem())
            onNodeWithTag("stop").performClick()
            mainClock.advanceTimeBy(100)
            mainClock.autoAdvance = true
        }

    private fun check(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            showPalette()
            tap("kit-view:Side")
            tap("kit-cat:Tiles")
            tap("kit:grass-ground")
            tap("kit-cat:Characters")
            tap("kit:hero-side")
            val hero = assertNotNull(state.selection, "the new piece is selected")
            assertEquals(
                "Side-view hero",
                state.scene
                    .find(hero)
                    ?.name
                    ?.substringBefore(" 1"),
            )
            tap("kit-cat:Items")
            tap("kit:coin")
            val coin =
                state.scene.objects
                    .first { it.name.startsWith("Coin") }
                    .id

            fun top(name: String) =
                state.scene.objects.first { it.name.startsWith(name) }.let {
                    val values = it.component("graphics:transform")!!.values
                    val height = it.component("graphics:sprite")!!.values["height"] as Double
                    (values["y"] as Double) to height
                }
            val (groundY, groundHeight) = top("Grass")
            val (coinY, coinHeight) = top("Coin")
            assertTrue(abs(coinY + coinHeight / 2 - (groundY - groundHeight / 2)) < 0.01, "the coin's bottom rests on the grass")
            screenshot(if (compact) "kit-phone-shelf.png" else "kit-desktop-shelf.png")

            val objects = state.scene.objects
            assertEquals(1, objects.count { it.name.startsWith("Grass") }, "the ground")
            assertEquals(1, objects.count { it.component("graphics:camera") != null }, "one camera")
            assertEquals(1, objects.count { it.name == "Score" }, "a Score label")
            assertEquals(3, objects.count { it.component("graphics:sprite") != null }, "ground, hero and coin")
            assertEquals(3, state.project.images.size)

            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(1_000)
            val session = assertNotNull(state.play)
            val world = session.scene.world
            val entity = assertNotNull(session.scene.entity(hero))

            fun y() = assertNotNull(world.get(entity, state.engine.graphics.transform)).y
            val before = y()
            mainClock.advanceTimeBy(1_000)
            assertNotNull(session.scene.entity(coin), "the coin is still there after a second with no input")
            val scoreLabel =
                state.scene.objects
                    .first { it.name == "Score" }
                    .id
            val score = assertNotNull(session.scene.entity(scoreLabel))
            assertEquals("Score: 0", assertNotNull(world.get(score, state.engine.graphics.text)).text, "no score yet")
            mainClock.advanceTimeBy(500)
            assertTrue(abs(y() - before) < 1e-6, "the hero rests on the ground: $before vs ${y()}")
            assertNull(state.playProblem())
            screenshot(if (compact) "kit-phone.png" else "kit-desktop.png")
            // Walk right with no dragging: the hero reaches the coin and Score reads 1.
            session.press(StandardActions.RIGHT, "touch")
            mainClock.advanceTimeBy(1_500)
            session.release(StandardActions.RIGHT, "touch")
            assertEquals("Score: 1", assertNotNull(world.get(score, state.engine.graphics.text)).text, "walking right collects the coin")
            onNodeWithTag("stop").performClick()
            mainClock.advanceTimeBy(100)
            mainClock.autoAdvance = true
        }

    private fun ComposeUiTest.screenshot(name: String) {
        val file =
            java.io
                .File("build/screenshots")
                .apply { mkdirs() }
                .resolve(name)
        javax.imageio.ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }
}
