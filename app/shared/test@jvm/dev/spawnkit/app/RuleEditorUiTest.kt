package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.Direction
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.Target
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Builds games with the visual rule editor, as a creator would, using only taps. */
@OptIn(ExperimentalTestApi::class)
class RuleEditorUiTest {
    private fun ComposeUiTest.tap(tag: String) {
        val node = onNodeWithTag(tag)
        // Nodes in scrolling panels are scrolled into view first; others are tapped directly.
        runCatching { node.performScrollTo() }
        node.performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.tapInDialog(tag: String) {
        // The block list scrolls inside the dialog on short screens; a chip below the fold is scrolled to first.
        val node = onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        node.performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.screenshot(name: String) {
        val file = File("build/screenshots").apply { mkdirs() }.resolve("$name.png")
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }

    @Test
    fun aScoreAndCollectGameIsBuiltWithTapsOnlyOnAPhoneAndPlays() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            showPalette()
            tap("add:Score")
            tap("add:Coin")
            val coin = checkNotNull(state.selection)
            // Move the coin three units right with the inspector's + button.
            tap("tab:Object")
            repeat(6) { tap("inc:$coin/graphics:transform/x") }
            tap("tab:Add")
            tap("add:Player")
            val player = checkNotNull(state.selection)

            // Player: When holding Right, move right.
            tap("tab:Rules")
            tap("add-rule")
            tapInDialog("kind:KeyHeld")
            tapInDialog("action:${StandardActions.RIGHT}")
            tapInDialog("block-done")
            tap("rule:0:add-do")
            tapInDialog("kind:Move")
            tapInDialog("direction:Right")
            tapInDialog("block-done")
            assertEquals(
                listOf(
                    RuleItem.Blocks(Rule(Condition.KeyHeld(StandardActions.RIGHT), actions = listOf(Action.Move(Direction.Right, 3.0)))),
                ),
                state.ruleItems(player),
            )

            // Coin: When touching player, add 1 to score, show it, and disappear.
            tap("tab:Scene")
            tap("object:Coin")
            tap("tab:Rules")
            tap("add-rule")
            tapInDialog("kind:Touching")
            tapInDialog("tag:player")
            tapInDialog("block-done")
            tap("rule:0:add-do")
            tapInDialog("kind:ChangeNumber")
            tapInDialog("target:score")
            tapInDialog("block-done")
            tap("rule:0:add-do")
            tapInDialog("kind:ShowNumber")
            tapInDialog("target:score")
            tapInDialog("block-done")
            tap("rule:0:add-do")
            tapInDialog("kind:RemoveSelf")
            tapInDialog("block-done")
            assertEquals(
                listOf(
                    RuleItem.Blocks(
                        Rule(
                            Condition.Touching("player"),
                            actions =
                                listOf(
                                    Action.ChangeNumber(Target.Tagged("score"), 1),
                                    Action.ShowNumber(Target.Tagged("score"), "Score: "),
                                    Action.RemoveSelf,
                                ),
                        ),
                    ),
                ),
                state.ruleItems(coin),
            )
            onNodeWithTag("rule:0:do:1").assertTextContains("Show score", substring = true)
            screenshot("builder-rules-phone")

            // Undo removes the last block; redo brings it back.
            tap("undo")
            assertEquals(2, (state.ruleItems(coin).single() as RuleItem.Blocks).rule.actions.size)
            tap("redo")

            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(100)
            val right = onNodeWithTag("control:${StandardActions.RIGHT}")
            right.performTouchInput { down(center) }
            mainClock.advanceTimeBy(2_000)
            right.performTouchInput { up() }
            mainClock.advanceTimeBy(100)
            val session = assertNotNull(state.play)
            val score = checkNotNull(state.scene.objects.firstOrNull { it.name == "Score" }).id
            val entity = checkNotNull(session.scene.entity(score))
            assertEquals(
                1L,
                session.scene.world
                    .get(entity, state.engine.gameplay.number)
                    ?.value,
            )
            assertEquals(
                "Score: 1",
                session.scene.world
                    .get(entity, state.engine.graphics.text)
                    ?.text,
            )
            onNodeWithTag("stop").performClick()
            mainClock.advanceTimeBy(100)
            mainClock.autoAdvance = true
        }

    @Test
    fun textBlocksCanBeEditedAndTimerControlsRespectTheEngineLimit() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            showPalette()
            tap("add:Score")
            val score = checkNotNull(state.selection)
            state.setRuleItems(score, listOf(RuleItem.Blocks(Rule(Condition.EverySeconds(86_400)))))
            waitForIdle()
            tap("tab:Rules")
            tap("rule:0:if:0")
            onNodeWithTag("inc:seconds").assertIsNotEnabled()
            tapInDialog("dec:seconds")
            onNodeWithTag("value:seconds").assertTextContains("86399")
            tapInDialog("inc:seconds")
            tapInDialog("block-done")
            tap("rule:0:add-do")
            tapInDialog("kind:SetText")
            onNodeWithTag("text").performTextReplacement("Game over")
            tapInDialog("block-done")
            assertEquals(
                listOf(RuleItem.Blocks(Rule(Condition.EverySeconds(86_400), actions = listOf(Action.SetText(Target.Self, "Game over"))))),
                state.ruleItems(score),
            )
        }

    @Test
    fun blocksCanBeChangedAndRemovedAndAdvancedRulesAreKept() =
        runDesktopComposeUiTest(width = 1440, height = 900) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            tap("add:Player")
            val player = checkNotNull(state.selection)
            val advanced =
                dev.spawnkit.program.Handler(
                    dev.spawnkit.program.Trigger.EveryTick,
                    emptyList(),
                    dev.spawnkit.program.SourceRef("custom", "Made by an agent"),
                )
            state.setRuleItems(
                player,
                listOf(RuleItem.Advanced(advanced), RuleItem.Blocks(Rule(Condition.Tapped, actions = listOf(Action.RemoveSelf)))),
            )
            waitForIdle()
            tap("panel:Rules")
            onNodeWithTag("rule:0:advanced").assertTextContains("Made by an agent", substring = true)
            screenshot("builder-rules-desktop")
            // Change the When block of the block rule from Tapped to Every 2 seconds.
            tap("rule:1:if:0")
            tapInDialog("block-change-kind")
            tapInDialog("kind:EverySeconds")
            tapInDialog("inc:seconds")
            tapInDialog("block-done")
            // Add an "And if", then remove the action.
            tap("rule:1:add-if")
            tapInDialog("kind:GameStarts")
            tapInDialog("block-done")
            tap("rule:1:do:0")
            tapInDialog("block-remove")
            assertEquals(
                listOf(RuleItem.Advanced(advanced), RuleItem.Blocks(Rule(Condition.EverySeconds(2), listOf(Condition.GameStarts)))),
                state.ruleItems(player),
            )
            tap("rule:1:delete")
            assertEquals(
                listOf<RuleItem>(RuleItem.Advanced(advanced)),
                state.ruleItems(player),
                "Deleting a block rule keeps advanced rules",
            )
        }

    @Test
    fun editingABlockOnAPhoneShowsItsSettingsFirst() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            showPalette()
            tap("add:Player")
            val player = checkNotNull(state.selection)
            state.setRuleItems(player, listOf(RuleItem.Blocks(Rule(Condition.EverySeconds(1), actions = listOf(Action.RemoveSelf)))))
            waitForIdle()
            tap("tab:Rules")

            tap("rule:0:if:0")

            // The block's settings come first; the list of other blocks waits behind Change.
            onNodeWithTag("inc:seconds").assertIsDisplayed()
            onNodeWithTag("kind:Tapped").assertDoesNotExist()
            onNodeWithTag("block-kind").assertTextContains("Every", substring = true)
            tapInDialog("block-change-kind")
            onNodeWithTag("kind:Tapped").assertExists()
            tapInDialog("kind:Tapped")
            tapInDialog("block-done")
            assertEquals(listOf(RuleItem.Blocks(Rule(Condition.Tapped, actions = listOf(Action.RemoveSelf)))), state.ruleItems(player))
        }

    @Test
    fun stepperLabelsStayWholeWithLargeText() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            val state = EditorState()
            state.apply(
                dev.spawnkit.editing.EditOperation
                    .AddObject(state.sceneId, "Clock", components = emptyList()),
            )
            val clock =
                state.scene.objects
                    .single()
                    .id
            state.selection = clock
            state.setRuleItems(clock, listOf(RuleItem.Blocks(Rule(Condition.EverySeconds(1), actions = listOf(Action.RemoveSelf)))))
            setContent {
                val density = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit
                            .Density(density.density, fontScale = 1.5f),
                ) {
                    MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) }
                }
            }
            showPalette()
            tap("tab:Rules")
            tap("rule:0:if:0")

            // The unit is not repeated when the name says it, and the label keeps whole words: no "Second / s (seco / nds)".
            onNodeWithTag("label:seconds").assertTextEquals("Seconds")
            val label = onNodeWithTag("label:seconds").getBoundsInRoot()
            assertTrue(label.bottom - label.top < 45.dp, "one line of 1.5× text: ${label.bottom - label.top}")
        }
}
