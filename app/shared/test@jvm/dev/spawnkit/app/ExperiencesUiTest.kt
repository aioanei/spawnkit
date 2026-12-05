package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.assistant.MemorySecretStore
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.app.editor.FirstLevelSteps
import dev.spawnkit.app.persistence.DesktopDraftStore
import dev.spawnkit.app.persistence.GameLives
import dev.spawnkit.app.persistence.GameMood
import dev.spawnkit.app.persistence.GameStyle
import dev.spawnkit.app.persistence.GameType
import dev.spawnkit.app.persistence.ProjectFile
import dev.spawnkit.app.persistence.ProjectFilePicker
import dev.spawnkit.app.persistence.ProjectFiles
import dev.spawnkit.app.persistence.ProjectSession
import dev.spawnkit.app.persistence.WizardChoices
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The two ways to create (#139): the first-run choice is remembered, Build it myself hides AI behind a small Ask AI
 * button and guides the first level, and Make a game with AI walks through the wizard. Phone and desktop.
 */
@OptIn(ExperimentalTestApi::class)
class ExperiencesUiTest {
    private class NoFiles : ProjectFiles {
        private val directory = Files.createTempDirectory(Files.createDirectories(Path.of("build")), "experiences-")
        override val drafts = DesktopDraftStore(directory.resolve("recovery"))
        override val picker =
            object : ProjectFilePicker {
                override fun open(result: (Result<ProjectFile?>) -> Unit) = result(Result.success(null))

                override fun create(
                    suggestedName: String,
                    result: (Result<ProjectFile?>) -> Unit,
                ) = result(Result.success(null))
            }
    }

    private fun ComposeUiTest.tap(tag: String) {
        val node = onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        node.performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.has(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theWizardDescribesTheChoicesToTheGameArchitect() {
        val prompt =
            WizardChoices(GameType.Platformer, GameStyle.Kit, GameMood.Spooky, GameLives.Hearts, timer = true, levels = 2).prompt()
        for (part in listOf(
            "platformer",
            "Sky Hopper",
            "pixel kit",
            "spooky",
            "hearts kit piece",
            "timer kit piece",
            "Make 2 levels",
            "spooky music kit piece",
        )) {
            assertTrue(part in prompt, "the description mentions $part: $prompt")
        }
        assertTrue("timer" !in WizardChoices(GameType.Tycoon).prompt(), "no timer unless chosen")
        assertTrue("the music kit piece" in WizardChoices(GameType.Tycoon).prompt(), "other moods get the cheerful music")
        assertEquals(6, GameType.entries.size)
    }

    @Test
    fun theFirstRunChoiceIsRemembered() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            val secrets = MemorySecretStore()
            val modes = CreatorModeState(secrets)
            assertNull(modes.mode, "nothing is preselected")
            var chosen: String? = null
            setContent { StudioTheme { CreatorWelcome({ chosen = it }, openFile = true, showBrand = true) } }
            screenshot("first-run-choice-phone")
            tap("welcome-mode:plain")
            assertEquals("mode:plain", chosen)
            modes.choose(CreatorMode.Plain)
            assertEquals(CreatorMode.Plain, CreatorModeState(secrets).mode, "a new start reads the choice back")
        }

    @Test
    fun aPhoneCreatorBuildsItThemselves() = plain(compact = true)

    @Test
    fun aDesktopCreatorBuildsItThemselves() = plain(compact = false)

    private fun plain(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val secrets = MemorySecretStore().apply { write(CreatorMode.NAME, CreatorMode.Plain.id) }
            val state = EditorState()
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state, secrets = secrets) } }
            val aiTab = if (compact) "tab:AI" else "panel:Assistant"
            assertTrue(!has(aiTab), "no AI tab in Build it myself")
            onNodeWithTag(if (compact) "tab:Add" else "panel:Properties").assertIsSelected()
            assertTrue(has("first-level-guide"))
            if (compact) screenshot("plain-phone")

            tap("kit-view:Side")
            tap("kit-cat:Tiles")
            tap("kit:grass-ground")
            tap("kit-cat:Characters")
            tap("kit:hero-side")
            tap("kit-cat:Items")
            tap("kit:coin")
            assertEquals(3, FirstLevelSteps.count { it.done(state) }, "three steps tick themselves off")
            mainClock.autoAdvance = false
            onNodeWithTag("play").performClick()
            mainClock.advanceTimeBy(200)
            onNodeWithTag("stop").performClick()
            mainClock.advanceTimeBy(100)
            mainClock.autoAdvance = true
            assertTrue(state.played)
            tap("guide-skip")
            assertTrue(!has("first-level-guide"), "the guide can be closed")

            tap("ask-ai")
            assertTrue(has(aiTab), "Ask AI brings the assistant")
            onNodeWithTag(aiTab).assertIsSelected()
        }

    @Test
    fun switchingBackToBuildItMyselfHidesTheAiTabAgain() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            val secrets = MemorySecretStore().apply { write(CreatorMode.NAME, CreatorMode.Plain.id) }
            val session = ProjectSession(NoFiles())
            setContent {
                MaterialTheme(
                    colorScheme = darkColorScheme(),
                ) { EditorScreen(session.state, projectSession = session, secrets = secrets) }
            }
            tap("ask-ai")
            assertTrue(has("tab:AI"))
            tap("project-menu")
            tap("project-mode")
            tap("project-menu")
            tap("project-mode")
            assertEquals(CreatorMode.Plain, CreatorModeState(secrets).mode)
            assertTrue(!has("tab:AI"), "Build it myself starts without the AI tab again")
        }

    @Test
    fun theFirstLevelGuideStartsOverForEachNewGame() {
        val state = EditorState()
        state.guideDismissed = true
        state.startPlay()
        state.loadProject(EditorState().project)
        assertTrue(!state.guideDismissed && !state.played, "a blank game gets the guide from the start")
        val kit = EditorState()
        for (piece in listOf("grass-ground", "hero-side", "coin")) {
            kit.applyCatalog(
                "add_kit_piece",
                mapOf(
                    "scene" to kit.sceneId,
                    "piece" to piece,
                    "x" to 0.0,
                    "y" to 0.0,
                ),
            )
        }
        state.loadProject(kit.project)
        assertTrue(state.guideDismissed, "a game that already has ground, a hero and a coin does not need it")
    }

    @Test
    fun signingInFromTheWizardComesBackToTheSameChoices() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            val secrets = MemorySecretStore().apply { write(CreatorMode.NAME, CreatorMode.WithAi.id) }
            val session = ProjectSession(NoFiles())
            setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    EditorScreen(session.state, projectSession = session, secrets = secrets, launch = "wizard")
                }
            }
            waitForIdle()
            tap("wizard-type:Runner")
            tap("wizard-next")
            tap("wizard-mood:Spooky")
            tap("wizard-next")
            tap("wizard-levels:2")
            tap("wizard-sign-in")
            assertTrue(!has("wizard"), "the wizard steps aside for signing in")
            assertTrue(has("account-back"), "the account screen opens")
            assertTrue(session.wizardAwaitsSignIn)

            // Signed in, the account screen's "Back to my game choices" brings the wizard back as it was.
            tap("account-back")
            session.resumeWizard()
            waitForIdle()
            assertTrue(has("wizard-levels:2"), "back on the last step")
            assertEquals(WizardChoices(GameType.Runner, mood = GameMood.Spooky, levels = 2), session.wizardChoices)
            tap("wizard-back")
            tap("wizard-back")
            tap("wizard-cancel")
            assertNull(session.wizardChoices, "Cancel forgets the choices")

            // Opened from the Project menu, the wizard always starts from the beginning.
            session.openWizard()
            waitForIdle()
            tap("wizard-type:Runner")
            tap("wizard-next")
            tap("wizard-next")
            tap("wizard-sign-in")
            tap("account-back")
            session.openWizard()
            waitForIdle()
            assertTrue(has("wizard-type:Runner") && session.wizardStep == 0 && session.wizardChoices == null)
        }

    @Test
    fun aPhoneCreatorWalksThroughTheWizard() = wizard(compact = true)

    @Test
    fun aDesktopCreatorWalksThroughTheWizard() = wizard(compact = false)

    private fun wizard(compact: Boolean) =
        runDesktopComposeUiTest(width = if (compact) 412 else 1440, height = if (compact) 915 else 900) {
            val secrets = MemorySecretStore().apply { write(CreatorMode.NAME, CreatorMode.WithAi.id) }
            val session = ProjectSession(NoFiles())
            setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    EditorScreen(session.state, projectSession = session, secrets = secrets, launch = "wizard")
                }
            }
            waitForIdle()
            assertTrue(has("wizard"), "Make a game with AI opens the wizard")
            assertTrue(
                GameType.entries.all {
                    onAllNodesWithTag("wizard-picture:${it.name}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                },
                "every kind shows its example game",
            )
            val adventure = "wizard-type:Adventure"
            onAllNodes(hasClickAction() and hasAnyDescendant(hasTestTag(adventure)), useUnmergedTree = true).assertCountEquals(0)
            tap(adventure)
            onNodeWithTag(adventure).assertIsSelected()
            screenshot(if (compact) "wizard-types-phone" else "wizard-types-desktop", dialog = true)
            tap("wizard-next")
            tap("wizard-mood:Spooky")
            tap("wizard-next")
            tap("wizard-lives:Lives")
            tap("wizard-timer:true")
            tap("wizard-levels:3")
            screenshot(if (compact) "wizard-phone" else "wizard-desktop", dialog = true)
            // Without SpawnKit AI or a key, the last step offers sign-in instead of building with the demo.
            assertTrue(has("wizard-sign-in"))
            tap("wizard-back")
            assertTrue(has("wizard-mood:Spooky"), "Back keeps the choices")
            tap("wizard-back")
            tap("wizard-cancel")
            assertTrue(!has("wizard"))
            assertNull(session.buildRequest)
        }

    private fun ComposeUiTest.screenshot(
        name: String,
        dialog: Boolean = false,
    ) {
        val file =
            java.io
                .File("build/screenshots")
                .apply { mkdirs() }
                .resolve("$name.png")
        val root = if (dialog) onAllNodes(isRoot()).onLast() else onAllNodes(isRoot()).onFirst()
        javax.imageio.ImageIO.write(root.captureToImage().toAwtImage(), "png", file)
    }
}
