package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.gameplay.ScreenEffect
import dev.spawnkit.gameplay.SoundEffect
import dev.spawnkit.gameplay.SoundPreset
import dev.spawnkit.player.LocalSoundOutput
import dev.spawnkit.player.SoundOutput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Bundle A in the builder (#134): a creator gives an object hearts, makes a hit sound in the rule dialog (hearing it
 * and rolling a variation), adds a shake, and hears the game's sounds in Play, in both layouts.
 */
@OptIn(ExperimentalTestApi::class)
class GameFeelUiTest {
    private class Recorder : SoundOutput {
        val played = mutableListOf<SoundEffect>()

        override fun play(sound: SoundEffect) {
            played += sound
        }
    }

    private fun ComposeUiTest.tap(tag: String) {
        val node = onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        node.performClick()
        waitForIdle()
    }

    @Test
    fun aPhoneCreatorMakesAHitSoundAndAShake() = check(compact = true)

    @Test
    fun aDesktopCreatorMakesAHitSoundAndAShake() = check(compact = false)

    private fun check(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val state = EditorState()
            val sounds = Recorder()
            setContent {
                CompositionLocalProvider(LocalSoundOutput provides sounds) {
                    MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) }
                }
            }
            showPalette()
            tap("add:Player")
            val player = assertNotNull(state.selection)
            if (compact) tap("tab:Object")
            tap("add-component:gameplay:health")
            assertNotNull(state.scene.find(player)?.component("gameplay:health"), "the inspector adds hearts")

            tap(if (compact) "tab:Rules" else "panel:Rules")
            tap("add-rule")
            tap("kind:WasHurt")
            tap("block-done")
            tap("rule:0:add-do")
            tap("kind:PlaySound")
            tap("preset:Hit")
            tap("sound-play")
            assertEquals(listOf(SoundEffect(SoundPreset.Hit)), sounds.played, "Play lets the creator hear it")
            tap("sound-vary")
            tap("sound-play")
            val varied = sounds.played.last()
            assertEquals(SoundPreset.Hit, varied.preset)
            assertTrue(varied.variation > 0, "a new variation was rolled")
            screenshot(if (compact) "sound-block-phone.png" else "sound-block-desktop.png")
            tap("block-done")
            tap("rule:0:add-do")
            tap("kind:ShakeCamera")
            tap("block-done")

            val rule = assertIs<RuleItem.Blocks>(state.ruleItems(player).single()).rule
            assertEquals(Condition.WasHurt, rule.condition)
            assertEquals(listOf(Action.PlaySound(varied), Action.ShowEffect(ScreenEffect.Shake(3, 0.3))), rule.actions)

            // A rule that plays a sound when the game starts is heard in Play.
            tap("add-rule")
            tap("kind:GameStarts")
            tap("block-done")
            tap("rule:1:add-do")
            tap("kind:PlaySound")
            tap("preset:Coin")
            tap("block-done")
            sounds.played.clear()
            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(500)
            assertEquals(listOf(SoundEffect(SoundPreset.Coin)), sounds.played)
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
        // The dialog is its own root, drawn last.
        javax.imageio.ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", file)
    }
}
