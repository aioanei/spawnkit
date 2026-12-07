package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.app.account.AccountState
import dev.spawnkit.app.account.FakeAccountService
import dev.spawnkit.app.assistant.MemorySecretStore
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.persistence.ProjectSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Publishing as the signed-in account, with My games, in the Release Manager (C11b). */
@OptIn(ExperimentalTestApi::class)
class MyGamesUiTest {
    private val server = FakeAccountService()
    private val secrets =
        MemorySecretStore().apply {
            write(AccountState.SERVER_NAME, "https://arcade.example.org")
            write(AccountState.TOKEN_NAME, FakeAccountService.TOKEN)
        }

    private fun ComposeUiTest.openRelease() {
        val session = ProjectSession(TestProjectFiles())
        setContent {
            MaterialTheme(colorScheme = SpawnKitColors) {
                EditorScreen(session.state, projectSession = session, secrets = secrets, accountService = { server })
            }
        }
        waitForIdle()
        showPalette()
        onNodeWithTag("add:Score").performClick()
        onNodeWithTag("project-menu").performClick()
        onNodeWithTag("project-release").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.tap(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.confirm(
        tag: String,
        successMessage: String,
    ) {
        onNodeWithTag(tag).performClick()
        waitUntil(timeoutMillis = 10_000) {
            onAllNodesWithText(successMessage, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun ComposeUiTest.publishAndUpdateTheChosenGame() {
        onNodeWithText("Publishing as Ada", substring = true).performScrollTo().assertIsDisplayed()
        repeat(2) {
            tap("release-publish")
            confirm("publish-confirm-yes", "Published to the Arcade as your game.")
        }
        assertEquals(2, server.published.size)
        onNodeWithTag("release-link").performScrollTo().assertIsDisplayed()
        assertEquals(2, onAllNodesWithTag("my-game", useUnmergedTree = true).fetchSemanticsNodes().size)

        val second = server.published[1]
        tap("my-game-update-${second.slug}")
        confirm("update-confirm-yes", "Updated \"${second.title}\" on the Arcade.")
        assertEquals(listOf(second.slug), server.republished, "only the game the creator picked is replaced")

        tap("my-game-unpublish-${second.slug}")
        confirm("unpublish-confirm-yes", "Its play link no longer works.")
        assertEquals(1, server.published.size)
        assertTrue(server.published.none { it.slug == second.slug })
    }

    @Test
    fun aPhonePublishesAsTheOwnerAndManagesMyGames() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            openRelease()
            publishAndUpdateTheChosenGame()
        }

    @Test
    fun aDesktopPublishesAsTheOwnerAndManagesMyGames() =
        runDesktopComposeUiTest(width = 1280, height = 800) {
            openRelease()
            publishAndUpdateTheChosenGame()
        }
}
