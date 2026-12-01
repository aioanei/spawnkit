package dev.spawnkit.app

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.editor.DefaultPresets
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

/** The AI panel's thread (C19): the prompt, the change it made with before and after, and the rule on request. */
@OptIn(ExperimentalTestApi::class)
class AiChangeUiTest {
    private fun collectGame() =
        EditorState().apply {
            listOf("Player" to 0.0, "Coin" to 3.0, "Score" to -4.0).forEach { (name, x) ->
                add(DefaultPresets.first { it.name == name }, x, 0.0)
            }
            selection = null
        }

    private fun ComposeUiTest.screenshot(name: String) {
        val file = File("build/screenshots").apply { mkdirs() }.resolve("$name.png")
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
    }

    private fun ComposeUiTest.texts(text: String) = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

    private fun checkChangeCard(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1280, height = if (compact) 915 else 800) {
            val state = collectGame()
            setContent { EditorScreen(state) }
            onNodeWithTag("assistant-example-0").performScrollTo().performClick()
            onNodeWithTag("assistant-ask").performClick()
            waitUntil(timeoutMillis = 10_000) { texts("Applied to your game") > 0 }
            onNodeWithTag("chat-change-1-0").performScrollTo().assertTextContains("Coin", substring = true)
            assertTrue(texts("Touching player") == 0, "the rule stays behind its disclosure")
            onNodeWithTag("chat-rule-1-0").performScrollTo().performClick()
            waitForIdle()
            assertTrue(texts("Touching player") > 0, "See the rule shows the When block")
            screenshot(if (compact) "ai-change-phone" else "ai-change-desktop")
        }

    @Test
    fun phoneShowsTheChangeAndItsRule() = checkChangeCard(compact = true)

    @Test
    fun desktopShowsTheChangeAndItsRule() = checkChangeCard(compact = false)

    @Test
    fun signedOutShowsAnExampleAndSignIn() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val state = EditorState()
            setContent { EditorScreen(state) }
            onNodeWithTag("assistant-example").assertIsDisplayed()
            screenshot("ai-example-desktop")
            onNodeWithTag("assistant-sign-in").performScrollTo().performClick()
            waitForIdle()
            onNodeWithTag("account-screen").assertIsDisplayed()
        }
}
