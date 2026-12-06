package dev.spawnkit.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.assistant.MemorySecretStore
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.app.persistence.ProjectSession
import dev.spawnkit.editing.Project
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The grayscale builder's top bar and tabs (C19) in both layouts. */
@OptIn(ExperimentalTestApi::class)
class StudioLayoutUiTest {
    private fun SemanticsNodeInteraction.screenshot(name: String) {
        val file = File("build/screenshots").apply { mkdirs() }.resolve("$name.png")
        ImageIO.write(captureToImage().toAwtImage(), "png", file)
    }

    @Test
    fun desktopTabsShowWhichPanelIsOpen() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val state = EditorState()
            setContent { EditorScreen(state) }
            onNodeWithTag("panel:Assistant").assertIsSelected()
            onNodeWithTag("panel:Properties").assertIsNotSelected()
            onNodeWithTag("add:Player").performScrollTo().performClick()
            waitForIdle()
            assertTrue(state.selection != null, "adding a Player selects it")
            onNodeWithTag("panel:Properties").assertIsSelected()
            onNodeWithTag("panel:Assistant").assertIsNotSelected()
            onRoot().screenshot("c19-layout-desktop")
        }

    @Test
    fun theTopBarShowsTheGameNameAtFullTouchHeight() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val state = EditorState()
            setContent { EditorScreen(state) }
            onNodeWithTag("game-name").assertTextEquals(state.project.name)
            val bar = onNodeWithTag("toolbar").getBoundsInRoot()
            assertTrue(bar.bottom - bar.top >= 64.dp, "top bar ${bar.bottom - bar.top}")
        }

    @Test
    fun theKeyboardOpensATab() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            setContent { EditorScreen(EditorState()) }
            onNodeWithTag("panel:Rules").requestFocus()
            onNodeWithTag("panel:Rules").performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            onNodeWithTag("panel:Rules").assertIsSelected()
            onNodeWithTag("rules").assertExists()
        }

    @Test
    fun phoneToolsHaveRoomForFormsOnATallPhone() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            setContent { EditorScreen(EditorState()) }
            for (tab in listOf("Add", "Object", "Rules")) {
                onNodeWithTag("tab:$tab").performClick()
                waitForIdle()
                val panel = onNodeWithTag("tools-panel").getBoundsInRoot()
                val height = panel.bottom - panel.top
                assertTrue(height >= 359.dp, "the $tab tab gets 360 dp on a 915 dp phone, as the AI tab does: $height")
            }
        }

    @Test
    fun phoneTabsShowWhichToolIsOpen() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            setContent { EditorScreen(EditorState()) }
            onNodeWithTag("tab:AI").assertIsSelected()
            onNodeWithTag("tab:Rules").performClick()
            onNodeWithTag("tab:Rules").assertIsSelected()
            onNodeWithTag("tab:AI").assertIsNotSelected()
            onNodeWithTag("game-name").assertIsDisplayed()
            onRoot().screenshot("c19-layout-phone")
        }

    @Test
    fun largeTextKeepsTheNarrowPhoneToolbarUsable() = checkPhoneToolbar(320)

    @Test
    fun enlargedTextGivesTheTitleMoreRoomOnAWiderPhone() = checkPhoneToolbar(480)

    private fun checkPhoneToolbar(width: Int) =
        runDesktopComposeUiTest(width = width, height = 915) {
            val session = ProjectSession(TestProjectFiles(), EditorState(project = Project.blank("My Forest Quest")))
            val secrets = MemorySecretStore().apply { write(CreatorMode.NAME, CreatorMode.Plain.id) }
            setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.5f)) {
                    EditorScreen(session.state, projectSession = session, secrets = secrets)
                }
            }
            onRoot().screenshot("phone-toolbar-$width-large-text")
            val title = mutableListOf<TextLayoutResult>()
            onNodeWithTag("game-name").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(title) }
            val layout = title.single()
            val info = "width=$width density=${layout.layoutInput.density} constraints=${layout.layoutInput.constraints} " +
                "size=${layout.size} lines=${layout.lineCount} wide=${layout.didOverflowWidth} tall=${layout.didOverflowHeight} " +
                "title=${onNodeWithTag("game-name").getBoundsInRoot()} play=${onNodeWithTag("play").getBoundsInRoot()}"
            println(info)
            assertFalse(layout.hasVisualOverflow, info)
            for (tag in listOf("project-menu", "play", "ask-ai", "undo", "redo", "object-menu")) {
                val control = onNodeWithTag(tag).assertIsDisplayed().getBoundsInRoot()
                assertTrue(control.right - control.left >= 48.dp && control.bottom - control.top >= 48.dp, "$tag keeps a full touch target")
                assertTrue(control.left >= 0.dp && control.right <= width.dp, "$tag fits a $width dp phone")
            }
            onNodeWithTag("tab:Rules").assertIsDisplayed()
            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(200)
            onNodeWithTag("show-boxes").assertIsDisplayed()
            onNodeWithTag("stop").assertIsDisplayed().performClick()
            mainClock.advanceTimeBy(200)
            onNodeWithTag("play").assertIsDisplayed()
        }
}
