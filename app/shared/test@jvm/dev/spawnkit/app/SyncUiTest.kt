package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.account.AccountState
import dev.spawnkit.app.account.FakeAccountService
import dev.spawnkit.app.assistant.MemorySecretStore
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.persistence.ProjectSession
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.ProjectCodec
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Save to my account and Open from my account in the Project menu (C11c), on a phone and a desktop. */
@OptIn(ExperimentalTestApi::class)
class SyncUiTest {
    private val server = FakeAccountService()

    private fun ComposeUiTest.open(signedIn: Boolean = true): ProjectSession {
        val secrets =
            MemorySecretStore().apply {
                if (signedIn) {
                    write(AccountState.SERVER_NAME, "https://arcade.example.org")
                    write(AccountState.TOKEN_NAME, FakeAccountService.TOKEN)
                }
            }
        val session = ProjectSession(TestProjectFiles())
        setContent {
            MaterialTheme(colorScheme = SpawnKitColors) {
                EditorScreen(session.state, projectSession = session, secrets = secrets, accountService = { server })
            }
        }
        waitForIdle()
        return session
    }

    private fun ComposeUiTest.tap(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.saveThenOpenAnotherGame() {
        val session = open()
        showPalette()
        tap("add:Player")
        tap("project-menu")
        tap("project-save-account")
        assertEquals(listOf("My game"), server.kept.map { it.first.name })
        onNodeWithTag("project-status").assertTextContains("Saved to your account (version 1)")

        tap("project-menu")
        runBlocking { server.createProject(FakeAccountService.TOKEN, ProjectCodec.encode(Project.blank("Moon Run"))) }
        tap("project-open-account")
        onNodeWithText("Open from my account").assertIsDisplayed()
        // Rows are containers: the newest game, Moon Run, is a child of the first one.
        onNode(hasText("Moon Run") and hasAnyAncestor(hasTestTag("account-project-0"))).assertIsDisplayed()
        tap("account-project-open-0")

        assertEquals("Moon Run", session.state.project.name, "nothing was unsaved, so it opens straight away")
        assertEquals(2, session.cloud?.id)
    }

    @Test
    fun aPhoneCreatorSavesToTheAccountAndOpensAnotherGame() =
        runDesktopComposeUiTest(width = 412, height = 915) { saveThenOpenAnotherGame() }

    @Test
    fun aDesktopCreatorSavesToTheAccountAndOpensAnotherGame() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            saveThenOpenAnotherGame()
        }

    @Test
    fun deletingAsksFirstAndSignedOutTheMenuOpensTheAccountScreen() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            runBlocking { server.createProject(FakeAccountService.TOKEN, ProjectCodec.encode(Project.blank("Moon Run"))) }
            open()
            tap("project-menu")
            tap("project-open-account")
            tap("account-project-delete-0")
            onNodeWithText("Delete Moon Run?").assertIsDisplayed()
            tap("account-project-delete-confirm")
            onNodeWithTag("account-projects-notice").assertTextContains("Deleted Moon Run from your account.")
            assertEquals(emptyList(), server.kept)
        }

    @Test
    fun signedOutSaveToMyAccountOpensTheAccountScreen() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            open(signedIn = false)
            tap("project-menu")
            tap("project-save-account")
            onNodeWithTag("account-screen").assertIsDisplayed()
            assertEquals(emptyList(), server.kept)
        }

    @Test
    fun aGuestKeepsSceneEditsWhileSigningInAndCanSaveThem() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val session = open(signedIn = false)
            tap("add:Player")
            val edited = session.state.project
            tap("project-menu")
            tap("project-save-account")
            onNodeWithText("Sign in to save this game", substring = true).assertIsDisplayed()

            onNodeWithTag("account-address").performTextReplacement("https://arcade.example.org")
            onNodeWithTag("account-email").performTextReplacement("ada@example.com")
            onNodeWithTag("account-password").performTextReplacement("correct horse")
            tap("account-sign-in")
            assertEquals(edited, session.state.project)
            assertEquals(emptyList(), server.kept)

            onNodeWithTag("account-continue").performScrollTo().performClick()
            waitForIdle()
            assertEquals(edited, session.state.project)
            assertEquals(
                listOf("Player"),
                ProjectCodec
                    .decode(server.kept.single().second)
                    .scenes
                    .single()
                    .objects
                    .map { it.name },
            )
        }
}
