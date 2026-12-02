package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Bundle C in the builder (#136), on phone and desktop: a creator makes a sign that speaks two lines when the game
 * starts, plays it, reads both lines (the game waits), and taps them away; then adds the Timer piece.
 */
@OptIn(ExperimentalTestApi::class)
class StoryUiTest {
    private fun ComposeUiTest.tap(tag: String) {
        val node = onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        node.performClick()
        waitForIdle()
    }

    @Test
    fun aPhoneCreatorMakesASignThatSpeaks() = check(compact = true)

    @Test
    fun aDesktopCreatorMakesASignThatSpeaks() = check(compact = false)

    private fun check(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            showPalette()
            tap("add:Box")
            val sign = assertNotNull(state.selection)
            tap(if (compact) "tab:Rules" else "panel:Rules")
            tap("add-rule")
            tap("kind:GameStarts")
            tap("block-done")
            for (words in listOf("Welcome to the forest", "Find the key")) {
                tap("rule:0:add-do")
                tap("kind:Say")
                onNodeWithTag("speaker").performTextReplacement("Sign")
                onNodeWithTag("text").performTextReplacement(words)
                tap("block-done")
            }
            assertEquals(
                listOf(
                    RuleItem.Blocks(
                        Rule(
                            Condition.GameStarts,
                            actions = listOf(Action.Say("Sign", "Welcome to the forest"), Action.Say("Sign", "Find the key")),
                        ),
                    ),
                ),
                state.ruleItems(sign),
            )

            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(500)
            onNodeWithTag("dialogue-speaker", useUnmergedTree = true).assertTextEquals("Sign")
            onNodeWithTag("dialogue-text", useUnmergedTree = true).assertTextEquals("Welcome to the forest")
            val session = assertNotNull(state.play)
            val tick = session.scene.world.tick
            mainClock.advanceTimeBy(500)
            assertEquals(tick, session.scene.world.tick, "the game waits for the player to read")
            screenshot(if (compact) "dialogue-phone.png" else "dialogue-desktop.png")
            onNodeWithTag("dialogue-layer").performClick()
            mainClock.advanceTimeBy(100)
            onNodeWithTag("dialogue-text", useUnmergedTree = true).assertTextEquals("Find the key")
            onNodeWithTag("dialogue-layer").performClick()
            mainClock.advanceTimeBy(500)
            assertTrue(onAllNodesWithTag("dialogue", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            assertTrue(session.scene.world.tick > tick, "play goes on")
            onNodeWithTag("stop").performClick()
            mainClock.advanceTimeBy(100)
            mainClock.autoAdvance = true

            if (compact) tap("tab:Add")
            tap("kit-cat:Items")
            tap("kit:timer")
            assertTrue(state.scene.objects.any { it.name == "Timer" && it.component("gameplay:countdown") != null })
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
